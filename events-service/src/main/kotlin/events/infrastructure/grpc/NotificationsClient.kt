package com.example.events.infrastructure.grpc

import com.example.contracts.NotificationsGrpcKt
import com.example.contracts.NotificationsRequest
import com.example.rpc.GrpcSupport
import com.example.rpc.rpcBudget
import jakarta.annotation.PreDestroy
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.TimeUnit

data class NotificationView(
    val id: String,
    val eventId: String,
    val applicationId: String,
    val decision: String,
    val createdAt: String,
)

@Component
class NotificationsClient(
    @Value("\${notifications.target}") target: String,
    @Value("\${internal.token}") private val token: String,
    @Value("\${grpc.deadline-ms:1500}") private val deadlineMs: Long,
) {
    private val channel = GrpcSupport.channel(target)

    suspend fun list(
        userId: UUID,
        page: Int,
        size: Int,
        correlationId: String,
    ): List<NotificationView> =
        rpcBudget {
            GrpcSupport.request {
                GrpcSupport
                    .authenticated(NotificationsGrpcKt.NotificationsCoroutineStub(channel), token, correlationId)
                    .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .listNotifications(
                        NotificationsRequest
                            .newBuilder()
                            .setUserId(userId.toString())
                            .setLimit(size)
                            .setOffset(page * size)
                            .build(),
                    ).itemsList
                    .map { NotificationView(it.id, it.eventId, it.applicationId, it.decision, it.createdAt) }
            }
        }

    @PreDestroy fun close() = GrpcSupport.close(channel)
}
