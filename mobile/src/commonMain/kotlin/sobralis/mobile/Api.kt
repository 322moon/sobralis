package sobralis.mobile

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal expect fun platformClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient

@Serializable
internal data class User(val id: String, val name: String, val email: String)

internal data class Session(val user: User, val authorization: String)

@Serializable
internal data class Meeting(
    val id: String,
    val organizerId: String,
    val title: String,
    val description: String,
    val city: String,
    val publicLocation: String? = null,
    val privateAddress: String? = null,
    val startsAt: String,
    val capacity: Int,
    val status: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val place: String
        get() = publicLocation ?: if (latitude != null && longitude != null) "$latitude, $longitude" else city
}

@Serializable
internal enum class ApplicationStatus(val label: String) {
    PENDING("Ожидает решения"),
    APPROVED("Одобрена"),
    REJECTED("Отклонена"),
    WITHDRAWN("Отозвана"),
}

@Serializable
internal data class Application(
    val id: String,
    val userId: String,
    val status: ApplicationStatus,
    val createdAt: String,
)

@Serializable
internal data class EventInput(
    val title: String,
    val description: String,
    val city: String,
    val publicLocation: String?,
    val privateAddress: String?,
    val startsAt: String,
    val capacity: Int,
    val latitude: Double?,
    val longitude: Double?,
)

@Serializable
private data class Registration(val email: String, val name: String, val password: String)

@Serializable
private data class Decision(val status: ApplicationStatus)

@Serializable
private data class Problem(val code: String? = null, val detail: String? = null)

internal class RequestFailure(val status: Int, val code: String? = null, message: String) : Exception(message) {
    val uncertain get() = status == 0 || status >= 500
}

internal class SobralisApi(baseUrl: String) {
    private val base = baseUrl.trimEnd('/') + "/api/v1"
    private val json = Json { ignoreUnknownKeys = true }
    private val client = platformClient {
        followRedirects = false
        // The user controls replays of commands, including after a lost response.
        install(HttpTimeout) {
            requestTimeoutMillis = 10_000
            connectTimeoutMillis = 5_000
        }
        install(ContentNegotiation) { json(this@SobralisApi.json) }
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun authenticate(email: String, password: String, name: String?): Session {
        val normalized = email.trim().lowercase()
        val credentials = "Basic ${Base64.encode("$normalized:$password".encodeToByteArray())}"
        val user = if (name == null) {
            call<User>("/users/me", auth = credentials)
        } else {
            call<User>("/users", HttpMethod.Post, body = Registration(normalized, name.trim(), password))
        }
        return Session(user, credentials)
    }

    suspend fun feed(city: String, page: Int): List<Meeting> =
        call("/events", query = mapOf("city" to city, "page" to "$page", "size" to "$PageSize"))

    suspend fun meeting(id: String, session: Session?): Meeting =
        call("/events/$id", auth = session?.authorization)

    suspend fun myApplication(id: String, session: Session): Application? =
        try {
            call<Application>("/events/$id/applications/me", auth = session.authorization)
        } catch (error: RequestFailure) {
            if (error.status == 404) null else throw error
        }

    suspend fun applications(id: String, session: Session): List<Application> =
        call("/events/$id/applications", auth = session.authorization)

    suspend fun create(input: EventInput, key: String, session: Session): Meeting =
        call("/events", HttpMethod.Post, session.authorization, input, key)

    suspend fun apply(id: String, session: Session): Application =
        call("/events/$id/applications", HttpMethod.Post, session.authorization)

    suspend fun decide(id: String, applicationId: String, status: ApplicationStatus, session: Session): Application =
        call("/events/$id/applications/$applicationId", HttpMethod.Patch, session.authorization, Decision(status))

    fun close() = client.close()

    private suspend inline fun <reified T> call(
        path: String,
        verb: HttpMethod = HttpMethod.Get,
        auth: String? = null,
        body: Any? = null,
        idempotencyKey: String? = null,
        query: Map<String, String> = emptyMap(),
    ): T = try {
        val response = client.request(base + path) {
            method = verb
            url { query.forEach { (key, value) -> parameters.append(key, value) } }
            header(HttpHeaders.Accept, "application/json, application/problem+json")
            header(HttpHeaders.CacheControl, "no-cache")
            auth?.let { header(HttpHeaders.Authorization, it) }
            idempotencyKey?.let { header("Idempotency-Key", it) }
            // Preserve concrete serializer types across the request boundary.
            when (body) {
                is Registration -> {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                is Decision -> {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                is EventInput -> {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                null -> Unit
                else -> error("Unsupported request body")
            }
        }
        if (!response.status.isSuccess()) {
            val text = response.bodyAsText()
            val problem = runCatching { json.decodeFromString<Problem>(text) }.getOrNull()
            val status = response.status.value
            val message = when (status) {
                401 -> "Проверь электронную почту и пароль."
                403 -> "Это действие недоступно для твоего аккаунта."
                503 -> "Сервис сейчас недоступен. Попробуй позже."
                504 -> "Сервер отвечает слишком долго. Попробуй ещё раз."
                in 400..499 -> problem?.detail?.takeIf { it.isNotBlank() } ?: "Сервер отклонил запрос."
                else -> "Не удалось выполнить запрос. Попробуй позже."
            }
            throw RequestFailure(status, problem?.code, message)
        }
        response.body<T>()
    } catch (error: CancellationException) {
        throw error
    } catch (error: RequestFailure) {
        throw error
    } catch (_: HttpRequestTimeoutException) {
        throw RequestFailure(504, message = "Сервер отвечает слишком долго. Попробуй ещё раз.")
    } catch (_: Exception) {
        throw RequestFailure(0, message = "Не удалось получить ответ сервера. Проверь подключение и попробуй ещё раз.")
    }

    companion object {
        const val PageSize = 20
    }
}
