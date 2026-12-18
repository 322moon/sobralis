package com.example.events.infrastructure.grpc

import com.example.contracts.*
import com.example.rpc.GrpcSupport
import com.example.rpc.rpcBudget
import io.grpc.ManagedChannel
import io.grpc.StatusRuntimeException
import jakarta.annotation.PreDestroy
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.TimeUnit

@Component
class UsersClient(
    @Value("\${users.target}") target: String,
    @Value("\${internal.token}") private val token: String,
    @Value("\${grpc.deadline-ms:1500}") private val deadlineMs: Long,
) {
    private val channel: ManagedChannel = GrpcSupport.channel(target)

    suspend fun register(
        email: String,
        name: String,
        password: String,
        correlationId: String,
    ): UserProfile =
        rpcBudget {
            GrpcSupport.request(safeToRetry = false) {
                stub(correlationId).register(
                    RegisterUserRequest
                        .newBuilder()
                        .setEmail(email)
                        .setName(name)
                        .setPassword(password)
                        .build(),
                )
            }
        }

    suspend fun get(
        id: UUID,
        correlationId: String,
    ): UserProfile =
        rpcBudget {
            GrpcSupport.request {
                stub(correlationId).getProfile(ProfileRequest.newBuilder().setId(id.toString()).build())
            }
        }

    fun authenticate(
        email: String,
        password: String,
        correlationId: String,
    ): UserProfile {
        repeat(2) { attempt ->
            try {
                return GrpcSupport
                    .authenticated(UsersGrpc.newBlockingStub(channel), token, correlationId)
                    .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .authenticate(
                        Credentials
                            .newBuilder()
                            .setEmail(email)
                            .setPassword(password)
                            .build(),
                    )
            } catch (error: StatusRuntimeException) {
                if (error.status.code != io.grpc.Status.Code.UNAVAILABLE || attempt != 0) throw GrpcSupport.remoteError(error)
            }
        }
        error("unreachable")
    }

    private fun stub(correlationId: String) =
        GrpcSupport
            .authenticated(
                UsersGrpcKt.UsersCoroutineStub(channel),
                token,
                correlationId,
            ).withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)

    @PreDestroy fun close() = GrpcSupport.close(channel)
}
