package com.example.notifications.infrastructure

import com.example.notifications.application.DecisionHandler
import com.example.notifications.application.DecisionMessage
import com.fasterxml.jackson.databind.ObjectMapper
import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import org.apache.kafka.clients.consumer.*
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.serialization.StringDeserializer
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.SmartLifecycle
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.Properties
import kotlin.random.Random

@Component
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ConditionalOnProperty(name = ["consumer.enabled"], havingValue = "true", matchIfMissing = true)
class DecisionConsumer(
    private val handler: DecisionHandler,
    private val mapper: ObjectMapper,
    private val kafka: KafkaTemplate<String, String>,
    @Value("\${spring.kafka.bootstrap-servers}") private val bootstrap: String,
    @Value("\${messaging.topic:application-decisions.v1}") private val topic: String,
) : SmartLifecycle {
    private val log = LoggerFactory.getLogger(javaClass)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Volatile private var running = false
    private var worker: Job? = null

    override fun start() {
        running = true
        worker =
            scope.launch {
                val properties =
                    Properties().apply {
                        put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap)
                        put(ConsumerConfig.GROUP_ID_CONFIG, "in-app-notifications-v1")
                        put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                        put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                        put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false")
                        put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
                        put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "10")
                        put(ConsumerConfig.METADATA_MAX_AGE_CONFIG, "1000")
                        put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, "300000")
                        put(ConsumerConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "5000")
                    }
                val consumer = KafkaConsumer<String, String>(properties)
                try {
                    consumer.subscribe(listOf(topic))
                    while (running) {
                        try {
                            val records = consumer.poll(Duration.ofMillis(500))
                            if (!records.isEmpty) log.debug("Received {} records", records.count())
                            for (record in records) {
                                var complete = false
                                var attempt = 0
                                while (!complete && running) {
                                    try {
                                        val message = decode(record)
                                        withTimeout(5_000) { handler.handle(message) }
                                        log.info("Notification committed: messageId={}, correlationId={}", message.messageId, message.correlationId)
                                        complete = true
                                    } catch (error: CancellationException) {
                                        if (!currentCoroutineContext().isActive) throw error
                                        delay(1_000)
                                    } catch (error: IllegalArgumentException) {
                                        try {
                                            val dead = ProducerRecord<String, String>("$topic.DLT", record.key(), record.value())
                                            dead.headers().add("failure-reason", "INVALID_MESSAGE".toByteArray())
                                            withTimeout(8_000) { kafka.send(dead).await() }
                                            complete = true
                                            log.warn("Invalid message sent to DLT: partition={}, offset={}", record.partition(), record.offset())
                                        } catch (failure: Exception) {
                                            if (failure is CancellationException && !currentCoroutineContext().isActive) throw failure
                                            delay(1_000)
                                        }
                                    } catch (error: Exception) {
                                        attempt++
                                        log.warn("Notification processing retry: partition={}, offset={}, attempt={}", record.partition(), record.offset(), attempt)
                                        delay((250L shl attempt.coerceAtMost(5)) + Random.nextLong(250))
                                    }
                                }
                                if (!complete) break
                                consumer.commitSync(mapOf(TopicPartition(record.topic(), record.partition()) to OffsetAndMetadata(record.offset() + 1)))
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            log.warn("Kafka poll/commit failed: {}", error.javaClass.simpleName)
                            consumer.unsubscribe()
                            consumer.subscribe(listOf(topic))
                            delay(1_000)
                        }
                    }
                } finally {
                    consumer.close(Duration.ofSeconds(3))
                }
            }
    }

    private fun decode(record: ConsumerRecord<String, String>): DecisionMessage =
        try {
            val message = mapper.readValue(record.value(), DecisionMessage::class.java)
            message.validate()
            require(record.key() == message.aggregateId.toString()) { "Wrong partition key" }
            message
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid decision envelope", error)
        }

    override fun isRunning() = running

    override fun getPhase() = Int.MAX_VALUE - 50

    override fun stop() {
        running = false
        runBlocking {
            if (withTimeoutOrNull(12_000) {
                    worker?.join()
                    true
                } == null
            ) {
                worker?.cancelAndJoin()
            }
        }
        scope.cancel()
    }
}
