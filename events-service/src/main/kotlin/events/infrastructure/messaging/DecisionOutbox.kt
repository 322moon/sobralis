package com.example.events.infrastructure.messaging

import com.example.events.domain.Participation
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.*
import org.slf4j.MDC
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "outbox")
class OutboxRecord(
    @Id val id: UUID,
    val aggregateId: UUID,
    @Column(columnDefinition = "text") val payload: String,
    val createdAt: Instant,
    val correlationId: String,
)

interface OutboxRepository : JpaRepository<OutboxRecord, UUID>

@Component
class DecisionOutbox(
    private val records: OutboxRepository,
    private val mapper: ObjectMapper,
) {
    fun record(application: Participation) {
        val id = UUID.randomUUID()
        val correlation = MDC.get("correlationId") ?: UUID.randomUUID().toString()
        val time = Instant.now()
        val payload =
            mapOf(
                "messageId" to id.toString(),
                "type" to "APPLICATION_DECIDED",
                "version" to 1,
                "occurredAt" to time.toString(),
                "aggregateId" to application.id.toString(),
                "applicationId" to application.id.toString(),
                "eventId" to application.eventId.toString(),
                "userId" to application.userId.toString(),
                "decision" to application.status.name,
                "correlationId" to correlation,
            )
        records.save(OutboxRecord(id, application.id, mapper.writeValueAsString(payload), time, correlation))
    }
}
