package com.example.notifications.application

import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Service
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait

@Service
class DecisionHandler(
    private val db: DatabaseClient,
    private val transaction: TransactionalOperator,
    private val deliveries: List<NotificationDelivery>,
) {
    suspend fun handle(message: DecisionMessage) {
        message.validate()
        transaction.executeAndAwait {
            val inserted =
                db
                    .sql(
                        """
                INSERT INTO inbox (consumer_name, message_id) VALUES ('in-app-v1', :id)
                ON CONFLICT DO NOTHING
            """,
                    ).bind("id", message.messageId)
                    .fetch()
                    .rowsUpdated()
                    .awaitSingle()
            if (inserted == 1L) deliveries.forEach { it.deliver(message) }
        }
    }
}
