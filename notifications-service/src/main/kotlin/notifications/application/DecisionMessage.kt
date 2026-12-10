package com.example.notifications.application

import java.time.Instant
import java.util.UUID

data class DecisionMessage(
    val messageId: UUID,
    val type: String,
    val version: Int,
    val occurredAt: Instant,
    val aggregateId: UUID,
    val applicationId: UUID,
    val eventId: UUID,
    val userId: UUID,
    val decision: String,
    val correlationId: String,
) {
    fun validate() {
        require(type == "APPLICATION_DECIDED" && version == 1) { "Unsupported message type or version" }
        require(aggregateId == applicationId) { "Invalid aggregate" }
        require(decision == "APPROVED" || decision == "REJECTED") { "Invalid decision" }
        require(correlationId.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Invalid correlation ID" }
    }
}
