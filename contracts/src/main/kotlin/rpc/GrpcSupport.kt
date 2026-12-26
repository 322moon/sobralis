package com.example.rpc

import com.example.common.error.*
import io.grpc.*
import io.grpc.stub.AbstractStub
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

object GrpcSupport {
    private val tokenKey = Metadata.Key.of("x-service-token", Metadata.ASCII_STRING_MARSHALLER)
    private val codeKey = Metadata.Key.of("business-code", Metadata.ASCII_STRING_MARSHALLER)
    private val correlationKey = Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER)
    val correlationContext: Context.Key<String> = Context.key("correlation-id")

    fun <T : AbstractStub<T>> authenticated(
        stub: T,
        token: String,
        correlationId: String,
    ): T {
        val headers =
            Metadata().apply {
                put(tokenKey, token)
                put(correlationKey, correlationId)
            }
        return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    fun interceptor(token: String): ServerInterceptor {
        require(token.length >= 24) { "SERVICE_TOKEN must contain at least 24 characters" }
        return object : ServerInterceptor {
            override fun <ReqT : Any, RespT : Any> interceptCall(
                call: ServerCall<ReqT, RespT>,
                headers: Metadata,
                next: ServerCallHandler<ReqT, RespT>,
            ): ServerCall.Listener<ReqT> {
                val supplied = headers.get(tokenKey).orEmpty()
                if (!MessageDigest.isEqual(token.toByteArray(), supplied.toByteArray())) {
                    call.close(Status.UNAUTHENTICATED, Metadata())
                    return object : ServerCall.Listener<ReqT>() {}
                }
                val id =
                    headers.get(correlationKey)?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,100}")) }
                        ?: UUID.randomUUID().toString()
                return Contexts.interceptCall(Context.current().withValue(correlationContext, id), call, headers, next)
            }
        }
    }

    suspend fun <T> boundary(action: suspend () -> T): T =
        try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: BusinessException) {
            val status =
                when (error) {
                    is ValidationException -> Status.INVALID_ARGUMENT
                    is NotFoundException -> Status.NOT_FOUND
                    is ForbiddenException -> Status.PERMISSION_DENIED
                    is ConflictException -> Status.ALREADY_EXISTS
                    is UnauthorizedException -> Status.UNAUTHENTICATED
                    is DependencyException -> Status.UNAVAILABLE
                }
            throw status.withDescription(error.message).asException(Metadata().apply { put(codeKey, error.code) })
        } catch (error: IllegalArgumentException) {
            throw Status.INVALID_ARGUMENT.withDescription("Некорректные данные запроса").asException()
        } catch (error: Exception) {
            org.slf4j.LoggerFactory
                .getLogger("grpc")
                .error("gRPC request failed, correlationId={}", correlationContext.get(), error)
            throw Status.INTERNAL.withDescription("Внутренняя ошибка сервиса").asException()
        }

    fun remoteError(error: Throwable): BusinessException {
        val status = Status.fromThrowable(error)
        val code = Status.trailersFromThrowable(error)?.get(codeKey)
        val detail = status.description.orEmpty()
        return when (status.code) {
            Status.Code.INVALID_ARGUMENT -> ValidationException(detail, code ?: "VALIDATION_ERROR")
            Status.Code.NOT_FOUND -> NotFoundException(detail, code ?: "NOT_FOUND")
            Status.Code.PERMISSION_DENIED -> ForbiddenException(detail, code ?: "FORBIDDEN")
            Status.Code.ALREADY_EXISTS, Status.Code.FAILED_PRECONDITION -> ConflictException(detail, code ?: "CONFLICT")
            Status.Code.UNAUTHENTICATED -> UnauthorizedException()
            Status.Code.DEADLINE_EXCEEDED -> DependencyException("Превышено время ожидания сервиса", timeout = true)
            else -> DependencyException("Сервис временно недоступен")
        }
    }

    suspend fun <T> request(
        safeToRetry: Boolean = true,
        action: suspend () -> T,
    ): T {
        repeat(if (safeToRetry) 2 else 1) { attempt ->
            try {
                return action()
            } catch (error: StatusException) {
                if (error.status.code != Status.Code.UNAVAILABLE || !safeToRetry || attempt != 0) throw remoteError(error)
                delay(50)
            } catch (error: StatusRuntimeException) {
                if (error.status.code != Status.Code.UNAVAILABLE || !safeToRetry || attempt != 0) throw remoteError(error)
                delay(50)
            }
        }
        error("unreachable")
    }

    fun channel(target: String): ManagedChannel =
        ManagedChannelBuilder
            .forTarget(target)
            .usePlaintext()
            .maxInboundMessageSize(1_048_576)
            .build()

    fun close(channel: ManagedChannel) {
        channel.shutdown()
        if (!channel.awaitTermination(5, TimeUnit.SECONDS)) channel.shutdownNow()
    }
}
