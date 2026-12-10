package com.example.events.infrastructure.persistence.r2dbc

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait
import java.time.Instant
import java.util.UUID

data class OutboxJob(
    val id: UUID,
    val aggregateId: UUID,
    val payload: String,
    val leaseToken: UUID,
    val attempts: Int,
)

@Repository
class OutboxStore(
    private val db: DatabaseClient,
    private val tx: TransactionalOperator,
) {
    suspend fun claim(limit: Int): List<OutboxJob> =
        tx.executeAndAwait {
            val token = UUID.randomUUID()
            db
                .sql(
                    """
            UPDATE outbox SET lease_token = :token, lease_until = now() + interval '30 seconds', attempts = attempts + 1
            WHERE id IN (
                SELECT id FROM outbox WHERE published_at IS NULL AND next_attempt_at <= now()
                  AND (lease_until IS NULL OR lease_until < now())
                ORDER BY created_at, id FOR UPDATE SKIP LOCKED LIMIT :limit
            ) RETURNING id, aggregate_id, payload, lease_token, attempts
        """,
                ).bind("token", token)
                .bind("limit", limit)
                .map { row, _ ->
                    OutboxJob(
                        row.get("id", UUID::class.java)!!,
                        row.get("aggregate_id", UUID::class.java)!!,
                        row.get("payload", String::class.java)!!,
                        row.get("lease_token", UUID::class.java)!!,
                        row.get("attempts", Integer::class.java)!!.toInt(),
                    )
                }.all()
                .asFlow()
                .toList()
        }

    suspend fun delivered(job: OutboxJob): Boolean =
        db
            .sql(
                """
        UPDATE outbox SET published_at = now(), lease_token = NULL, lease_until = NULL
        WHERE id = :id AND lease_token = :token AND published_at IS NULL
    """,
            ).bind("id", job.id)
            .bind("token", job.leaseToken)
            .fetch()
            .rowsUpdated()
            .awaitSingle() == 1L

    suspend fun retry(
        job: OutboxJob,
        next: Instant,
    ) {
        db
            .sql(
                """
            UPDATE outbox SET lease_token = NULL, lease_until = NULL, next_attempt_at = :next
            WHERE id = :id AND lease_token = :token AND published_at IS NULL
        """,
            ).bind("id", job.id)
            .bind("token", job.leaseToken)
            .bind("next", next)
            .fetch()
            .rowsUpdated()
            .awaitSingle()
    }
}
