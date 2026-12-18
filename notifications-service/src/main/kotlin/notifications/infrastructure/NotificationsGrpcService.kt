package com.example.notifications.infrastructure

import com.example.contracts.*
import com.example.rpc.GrpcSupport
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.reactive.asFlow
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
class NotificationsGrpcService(
    private val db: DatabaseClient,
) : NotificationsGrpcKt.NotificationsCoroutineImplBase() {
    override suspend fun listNotifications(request: NotificationsRequest): NotificationsResponse =
        GrpcSupport.boundary {
            val userId = UUID.fromString(request.userId)
            require(request.limit in 1..100 && request.offset in 0..1_000_000) { "Invalid pagination" }
            val items =
                db
                    .sql(
                        """
            SELECT id, event_id, application_id, decision, created_at FROM notifications
            WHERE user_id = :user ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset
        """,
                    ).bind("user", userId)
                    .bind("limit", request.limit)
                    .bind("offset", request.offset)
                    .map { row, _ ->
                        NotificationItem
                            .newBuilder()
                            .setId(requireNotNull(row.get("id", UUID::class.java)).toString())
                            .setEventId(requireNotNull(row.get("event_id", UUID::class.java)).toString())
                            .setApplicationId(requireNotNull(row.get("application_id", UUID::class.java)).toString())
                            .setDecision(row.get("decision", String::class.java)!!)
                            .setCreatedAt(requireNotNull(row.get("created_at", Instant::class.java)).toString())
                            .build()
                    }.all()
                    .asFlow()
                    .toList()
            NotificationsResponse.newBuilder().addAllItems(items).build()
        }
}
