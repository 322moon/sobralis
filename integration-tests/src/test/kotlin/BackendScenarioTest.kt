package com.example.integration

import com.example.contracts.*
import com.example.events.EventsApplication
import com.example.events.application.CreateEvent
import com.example.events.application.EventService
import com.example.events.domain.ParticipationStatus
import com.example.events.infrastructure.messaging.OutboxPublisher
import com.example.events.infrastructure.persistence.r2dbc.OutboxStore
import com.example.notifications.NotificationsApplication
import com.example.notifications.application.DecisionHandler
import com.example.notifications.application.DecisionMessage
import com.example.notifications.application.NotificationDelivery
import com.example.notifications.infrastructure.InAppNotificationDelivery
import com.example.rpc.GrpcServer
import com.example.users.UsersApplication
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import kotlinx.coroutines.*
import org.apache.kafka.clients.consumer.*
import org.apache.kafka.common.serialization.StringDeserializer
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.kafka.KafkaContainer
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Properties
import java.util.UUID
import java.util.concurrent.TimeUnit

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class BackendScenarioTest {
    private val usersDb = PostgreSQLContainer<Nothing>("postgres:16.6-alpine")
    private val eventsDb = PostgreSQLContainer<Nothing>("postgres:16.6-alpine")
    private val notificationsDb = PostgreSQLContainer<Nothing>("postgres:16.6-alpine")
    private val kafka = KafkaContainer("apache/kafka:3.8.0")
    private lateinit var users: ConfigurableApplicationContext
    private lateinit var events: ConfigurableApplicationContext
    private lateinit var notifications: ConfigurableApplicationContext
    private val mapper = ObjectMapper().findAndRegisterModules()
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()
    private val token = "integration-only-service-token-123456789"
    private val password = "test-password-123"
    private var usersPort = 0
    private var notificationsPort = 0
    private lateinit var base: String

    @BeforeAll
    fun start() {
        org.testcontainers.lifecycle.Startables
            .deepStart(usersDb, eventsDb, notificationsDb, kafka)
            .join()
        // Simulate an existing monolith schema/data before applying service migrations.
        Flyway
            .configure()
            .dataSource(eventsDb.jdbcUrl, eventsDb.username, eventsDb.password)
            .locations("classpath:db/events")
            .target("1")
            .load()
            .migrate()
        val legacy =
            JdbcTemplate(
                org.springframework.jdbc.datasource
                    .DriverManagerDataSource(eventsDb.jdbcUrl, eventsDb.username, eventsDb.password),
            )
        val legacyUser = UUID.randomUUID()
        legacy.update("INSERT INTO users VALUES (?,?,?, ?,now())", legacyUser, "legacy@example.com", "Legacy", "not-used-for-auth")
        legacy.update("INSERT INTO events VALUES (?,?,?,?,?,?,?,?,?,?,now())", UUID.randomUUID(), legacyUser, "Legacy event", "Saved", "Москва", "Арбат", "Private", java.sql.Timestamp.from(Instant.now().plusSeconds(86400)), 2, "ACTIVE")
        usersPort = port()
        notificationsPort = port()
        users = startContext(UsersApplication::class.java, "users", usersDb, mapOf("grpc.port" to "$usersPort"))
        notifications = startContext(NotificationsApplication::class.java, "notifications", notificationsDb, mapOf("grpc.port" to "$notificationsPort"))
        events =
            startContext(
                EventsApplication::class.java,
                "events",
                eventsDb,
                mapOf(
                    "users.target" to "localhost:$usersPort",
                    "notifications.target" to "localhost:$notificationsPort",
                ),
            )
        base = "http://localhost:${events.environment.getProperty("local.server.port")}/api/v1"
    }

    private fun startContext(
        type: Class<*>,
        name: String,
        db: PostgreSQLContainer<*>,
        extra: Map<String, String>,
    ): ConfigurableApplicationContext {
        val settings =
            mapOf(
                "spring.config.location" to "classpath:$name.yaml",
                "server.port" to "0",
                "internal.token" to token,
                "spring.datasource.url" to db.jdbcUrl,
                "spring.datasource.username" to db.username,
                "spring.datasource.password" to db.password,
                "spring.flyway.url" to db.jdbcUrl,
                "spring.flyway.user" to db.username,
                "spring.flyway.password" to db.password,
                "spring.r2dbc.url" to db.jdbcUrl.replace("jdbc:", "r2dbc:"),
                "spring.r2dbc.username" to db.username,
                "spring.r2dbc.password" to db.password,
                "spring.kafka.bootstrap-servers" to kafka.bootstrapServers,
                "logging.level.root" to "WARN",
                "spring.jmx.enabled" to "false",
            ) + extra
        return SpringApplicationBuilder(type).run(*settings.map { "--${it.key}=${it.value}" }.toTypedArray())
    }

    @AfterAll
    fun stop() {
        if (::events.isInitialized) events.close()
        if (::notifications.isInitialized) notifications.close()
        if (::users.isInitialized) users.close()
        kafka.stop()
        notificationsDb.stop()
        eventsDb.stop()
        usersDb.stop()
    }

    @Test
    @Order(1)
    fun `REST scenario crosses users gRPC and decision Kafka into notification gRPC`() {
        val owner = register()
        val guest = register()
        val created = request("POST", "/events", body = createBody(), user = owner)
        assertEquals(201, created.status)
        val id = created.body["id"].asText()
        assertNull(request("GET", "/events/$id").body["privateAddress"].textValue())
        assertEquals(403, request("POST", "/events/$id/cancel", user = guest).status)
        val application = request("POST", "/events/$id/applications", user = guest)
        assertEquals(201, application.status)
        val app = application.body["id"].asText()
        assertEquals(409, request("POST", "/events/$id/applications", user = guest).status)
        val decision = request("PATCH", "/events/$id/applications/$app", mapOf("status" to "APPROVED"), owner)
        assertEquals(200, decision.status)
        eventually {
            val result = request("GET", "/notifications", user = guest)
            assertEquals(200, result.status)
            assertTrue(result.body.any { it["applicationId"].asText() == app && it["decision"].asText() == "APPROVED" })
        }
        assertEquals(0, request("GET", "/notifications", user = owner).body.size())
        assertEquals("Закрытый адрес", request("GET", "/events/$id", user = guest).body["privateAddress"].asText())
        assertEquals(200, request("POST", "/events/$id/applications/me/withdraw", user = guest).status)
        assertTrue(request("GET", "/events/$id", user = guest).body["privateAddress"].isNull)
        assertEquals(204, request("POST", "/events/$id/cancel", user = owner).status)
        assertEquals("CANCELLED", request("GET", "/events/$id").body["status"].asText())
    }

    @Test
    @Order(2)
    fun `coordinates privacy validation and idempotent creation`() {
        val owner = register()
        val body =
            createBody().toMutableMap().apply {
                remove("publicLocation")
                put("latitude", 55.7)
                put("longitude", 37.6)
            }
        val key = UUID.randomUUID().toString()
        val first = request("POST", "/events", body, owner, key)
        assertEquals(201, first.status)
        assertTrue(first.body["publicLocation"].isNull)
        assertEquals(55.7, first.body["latitude"].asDouble())
        assertEquals(first.body, request("POST", "/events", body, owner, key).body)
        assertEquals(409, request("POST", "/events", body + ("title" to "Другая встреча"), owner, key).status)
        assertEquals(400, request("POST", "/events", body - "longitude", owner).status)
        assertEquals(400, request("POST", "/events", body + ("latitude" to 91), owner).status)
        assertEquals(400, request("POST", "/events", createBody() - "publicLocation", owner).status)
        assertEquals(400, request("POST", "/events", createBody() + ("startsAt" to "2000-01-01T00:00:00Z"), owner).status)
        assertEquals(400, request("POST", "/events", createBody() + ("capacity" to 0), owner).status)
        assertEquals(401, request("GET", "/users/me").status)
        assertEquals(401, request("GET", "/users/me", user = owner, pass = "wrong-password").status)
        assertEquals(404, request("GET", "/events/${UUID.randomUUID()}").status)
        val profile = request("GET", "/users/me", user = owner)
        assertFalse(profile.body.has("passwordHash"))
        val usersJdbc =
            JdbcTemplate(
                org.springframework.jdbc.datasource
                    .DriverManagerDataSource(usersDb.jdbcUrl, usersDb.username, usersDb.password),
            )
        val hash = usersJdbc.queryForObject("SELECT password_hash FROM users WHERE email=?", String::class.java, owner)!!
        assertNotEquals(password, hash)
        assertTrue(
            org.springframework.security.crypto.bcrypt
                .BCryptPasswordEncoder()
                .matches(password, hash),
        )
        val secondUser = register()
        assertNotEquals(hash, usersJdbc.queryForObject("SELECT password_hash FROM users WHERE email=?", String::class.java, secondUser))
        assertTrue(profile.correlation.isNotEmpty())
    }

    @Test
    @Order(3)
    fun `last seat and duplicate applications remain protected`() =
        runBlocking {
            val service = events.getBean(EventService::class.java)
            val owner = UUID.randomUUID()
            val event = service.create(owner, CreateEvent("Настолки", "Вместе", "Москва", "Арбат", null, Instant.now().plusSeconds(86400), 1))
            val a = service.apply(event.id, UUID.randomUUID())
            val b = service.apply(event.id, UUID.randomUUID())
            val results =
                listOf(a, b)
                    .map { application ->
                        async(Dispatchers.IO) {
                            try {
                                service.decide(event.id, application.id, owner, ParticipationStatus.APPROVED)
                                "approved"
                            } catch (_: com.example.common.error.ConflictException) {
                                "full"
                            }
                        }
                    }.awaitAll()
            assertEquals(listOf("approved", "full"), results.sorted())
            val approved = service.applications(event.id, owner).single { it.status == ParticipationStatus.APPROVED }
            service.withdraw(event.id, approved.userId)
            val pending = service.applications(event.id, owner).single { it.status == ParticipationStatus.PENDING }
            service.decide(event.id, pending.id, owner, ParticipationStatus.APPROVED)
            val other = service.create(owner, CreateEvent("Встреча", "Вместе", "Москва", "Арбат", null, Instant.now().plusSeconds(86400), 1))
            val guest = UUID.randomUUID()
            val duplicates =
                (1..2)
                    .map {
                        async(Dispatchers.IO) {
                            try {
                                service.apply(other.id, guest)
                                "created"
                            } catch (_: com.example.common.error.ConflictException) {
                                "duplicate"
                            }
                        }
                    }.awaitAll()
            assertEquals(listOf("created", "duplicate"), duplicates.sorted())
            val application = service.myApplication(other.id, guest)
            listOf(
                async(Dispatchers.IO) { service.cancel(other.id, owner) },
                async(Dispatchers.IO) {
                    try {
                        service.decide(other.id, application.id, owner, ParticipationStatus.APPROVED)
                    } catch (_: com.example.common.error.ConflictException) {
                    }
                },
            ).awaitAll()
            assertNull(service.get(other.id, guest).privateAddress)
        }

    @Test
    @Order(4)
    fun `rollback includes decision and outbox and publisher sees only committed rows`() =
        runBlocking {
            val service = events.getBean(EventService::class.java)
            val publisher = events.getBean(OutboxPublisher::class.java)
            publisher.stop()
            val jdbc = events.getBean(JdbcTemplate::class.java)
            jdbc.update("DELETE FROM outbox")
            val owner = UUID.randomUUID()
            val event = service.create(owner, CreateEvent("Встреча", "Вместе", "Москва", "Арбат", null, Instant.now().plusSeconds(86400), 1))
            val application = service.apply(event.id, UUID.randomUUID())
            val tx = TransactionTemplate(events.getBean("transactionManager", PlatformTransactionManager::class.java))
            assertThrows(IllegalStateException::class.java) {
                tx.executeWithoutResult {
                    service.decide(event.id, application.id, owner, ParticipationStatus.APPROVED)
                    // R2DBC uses a different connection and cannot observe the uncommitted outbox.
                    runBlocking { assertTrue(events.getBean(OutboxStore::class.java).claim(4).isEmpty()) }
                    throw IllegalStateException("force rollback")
                }
            }
            assertEquals(ParticipationStatus.PENDING, service.myApplication(event.id, application.userId).status)
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM outbox", Int::class.java)!!)
            publisher.start()
        }

    @Test
    @Order(5)
    fun `outbox leases have single ownership and expired work is recovered`() =
        runBlocking {
            val publisher = events.getBean(OutboxPublisher::class.java)
            publisher.stop()
            val jdbc = events.getBean(JdbcTemplate::class.java)
            jdbc.update("DELETE FROM outbox")
            val id = UUID.randomUUID()
            jdbc.update("INSERT INTO outbox(id,aggregate_id,payload,created_at,correlation_id) VALUES (?,?,?,now(),?)", id, UUID.randomUUID(), "{}", "test")
            val store = events.getBean(OutboxStore::class.java)
            val claimed = listOf(async { store.claim(1) }, async { store.claim(1) }).awaitAll().flatten()
            assertEquals(1, claimed.size)
            val old = claimed.single()
            jdbc.update("UPDATE outbox SET lease_until=now()-interval '1 second' WHERE id=?", id)
            val recovered = store.claim(1).single()
            assertNotEquals(old.leaseToken, recovered.leaseToken)
            assertFalse(store.delivered(old))
            assertTrue(store.delivered(recovered))
            publisher.start()
        }

    @Test
    @Order(6)
    fun `inbox absorbs duplicates and rolls back together with notification`() =
        runBlocking {
            val handler = notifications.getBean(DecisionHandler::class.java)
            val message = message()
            (1..4).map { async { handler.handle(message) } }.awaitAll()
            val db = notifications.getBean(DatabaseClient::class.java)
            val jdbc =
                JdbcTemplate(
                    org.springframework.jdbc.datasource
                        .DriverManagerDataSource(notificationsDb.jdbcUrl, notificationsDb.username, notificationsDb.password),
                )
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE id=?", Int::class.java, message.messageId)!!)
            val normal = notifications.getBean(InAppNotificationDelivery::class.java)
            val failing =
                DecisionHandler(
                    db,
                    notifications.getBean(TransactionalOperator::class.java),
                    listOf(
                        normal,
                        object : NotificationDelivery {
                            override suspend fun deliver(message: DecisionMessage) {
                                error("force rollback")
                            }
                        },
                    ),
                )
            val failure = message()
            assertThrows(IllegalStateException::class.java) { runBlocking { failing.handle(failure) } }
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM inbox WHERE message_id=?", Int::class.java, failure.messageId)!!)
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE id=?", Int::class.java, failure.messageId)!!)
            handler.handle(failure)
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE id=?", Int::class.java, failure.messageId)!!)
        }

    @Test
    @Order(7)
    fun `invalid Kafka message reaches DLT and duplicate decision has one effect`() {
        @Suppress("UNCHECKED_CAST")
        val producer = events.getBean(KafkaTemplate::class.java) as KafkaTemplate<String, String>
        val valid = message()
        producer.send("application-decisions.v1", valid.aggregateId.toString(), mapper.writeValueAsString(valid)).get(10, TimeUnit.SECONDS)
        producer.send("application-decisions.v1", valid.aggregateId.toString(), mapper.writeValueAsString(valid)).get(10, TimeUnit.SECONDS)
        producer.send("application-decisions.v1", "invalid-test", "{bad json}").get(10, TimeUnit.SECONDS)
        val jdbc =
            JdbcTemplate(
                org.springframework.jdbc.datasource
                    .DriverManagerDataSource(notificationsDb.jdbcUrl, notificationsDb.username, notificationsDb.password),
            )
        eventually { assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE id=?", Int::class.java, valid.messageId)!!) }
        val properties =
            Properties().apply {
                put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.bootstrapServers)
                put(ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString())
                put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
                put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
            }
        KafkaConsumer<String, String>(properties).use { consumer ->
            consumer.subscribe(listOf("application-decisions.v1.DLT"))
            var found = false
            eventually {
                found = found || consumer.poll(Duration.ofMillis(500)).any { it.key() == "invalid-test" }
                assertTrue(found)
            }
        }
    }

    @Test
    @Order(75)
    fun `Kafka outage keeps decision successful and delivers after recovery`() {
        val owner = register()
        val guest = register()
        val event = request("POST", "/events", createBody(), owner).body["id"].asText()
        val app = request("POST", "/events/$event/applications", user = guest).body["id"].asText()
        kafka.dockerClient.pauseContainerCmd(kafka.containerId).exec()
        try {
            assertEquals(200, request("PATCH", "/events/$event/applications/$app", mapOf("status" to "REJECTED"), owner).status)
            val jdbc = events.getBean(JdbcTemplate::class.java)
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM outbox WHERE aggregate_id=? AND published_at IS NULL", Int::class.java, UUID.fromString(app))!!)
            Thread.sleep(6_000)
        } finally {
            kafka.dockerClient.unpauseContainerCmd(kafka.containerId).exec()
        }
        eventually {
            assertTrue(request("GET", "/notifications", user = guest).body.any { it["applicationId"].asText() == app })
        }
    }

    @Test
    @Order(76)
    fun `existing monolith event survives migration and JPA and R2DBC coexist`() {
        val jdbc = events.getBean(JdbcTemplate::class.java)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM events WHERE title='Legacy event' AND latitude IS NULL", Int::class.java)!!)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM legacy_users WHERE email='legacy@example.com'", Int::class.java)!!)
        val flyway = events.getBean(Flyway::class.java)
        flyway.validate()
        assertEquals(0, flyway.migrate().migrationsExecuted)
    }

    @Test
    @Order(80)
    fun `users unavailable fails closed and notification outage returns 503`() {
        val owner = register()
        notifications.getBean(GrpcServer::class.java).stop()
        assertEquals(503, request("GET", "/notifications", user = owner).status)
        // Healthy event reads do not depend on the notifications service.
        assertEquals(200, request("GET", "/events").status)
        users.getBean(GrpcServer::class.java).stop()
        val result = request("POST", "/events", createBody(), owner)
        assertEquals(503, result.status)
        assertEquals(200, request("GET", "/events").status)
    }

    private fun message() = DecisionMessage(UUID.randomUUID(), "APPLICATION_DECIDED", 1, Instant.now(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "APPROVED", "integration").let { it.copy(aggregateId = it.applicationId) }

    private fun port() = ServerSocket(0).use { it.localPort }

    private fun createBody(): Map<String, Any> = mapOf("title" to "Настолки", "description" to "Вместе", "city" to "Москва", "publicLocation" to "Арбат", "privateAddress" to "Закрытый адрес", "startsAt" to Instant.now().plusSeconds(86400).toString(), "capacity" to 1)

    private fun register(): String {
        val email = "${UUID.randomUUID()}@example.com"
        assertEquals(201, request("POST", "/users", mapOf("email" to email, "name" to "Участник", "password" to password)).status)
        return email
    }

    private data class Response(
        val status: Int,
        val body: JsonNode,
        val correlation: String,
    )

    private fun request(
        method: String,
        path: String,
        body: Any? = null,
        user: String? = null,
        key: String? = null,
        pass: String = password,
    ): Response {
        val request =
            HttpRequest
                .newBuilder(URI.create(base + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
        if (user != null) request.header("Authorization", "Basic " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray()))
        if (key != null) request.header("Idempotency-Key", key)
        val payload = if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))
        val result = client.send(request.method(method, payload).build(), HttpResponse.BodyHandlers.ofString())
        return Response(result.statusCode(), if (result.body().isEmpty()) mapper.nullNode() else mapper.readTree(result.body()), result.headers().firstValue("X-Correlation-ID").orElse(""))
    }

    private fun eventually(check: () -> Unit) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45)
        var failure: Throwable? = null
        while (System.nanoTime() < deadline) {
            try {
                check()
                return
            } catch (error: AssertionError) {
                failure = error
            }
            Thread.sleep(200)
        }
        throw AssertionError("Condition did not become true", failure)
    }
}
