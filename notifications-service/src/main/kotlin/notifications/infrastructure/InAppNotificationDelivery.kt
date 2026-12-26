package com.example.notifications.infrastructure

import com.example.notifications.application.DecisionMessage
import com.example.notifications.application.NotificationDelivery
import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component

@Component
class InAppNotificationDelivery(
    private val db: DatabaseClient,
) : NotificationDelivery {
    override suspend fun deliver(message: DecisionMessage) {
        db
            .sql(
                """
            INSERT INTO notifications (id, user_id, event_id, application_id, decision, created_at)
            VALUES (:id, :user, :event, :application, :decision, :created)
        """,
            ).bind("id", message.messageId)
            .bind("user", message.userId)
            .bind("event", message.eventId)
            .bind("application", message.applicationId)
            .bind("decision", message.decision)
            .bind("created", message.occurredAt)
            .fetch()
            .rowsUpdated()
            .awaitSingle()
    }
}
