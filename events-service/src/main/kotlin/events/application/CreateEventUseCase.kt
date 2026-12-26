package com.example.events.application

import com.example.common.error.ConflictException
import com.example.common.error.ValidationException
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.*
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.util.UUID

@Entity
@Table(name = "command_receipts")
class CommandReceipt(
    @Id @Column(length = 150) val id: String,
    @Column(length = 64) val fingerprint: String,
    @Column(columnDefinition = "text") val response: String,
)

interface CommandReceiptRepository : JpaRepository<CommandReceipt, String>

@Service
class CreateEventUseCase(
    private val service: EventService,
    private val receipts: CommandReceiptRepository,
    private val entityManager: EntityManager,
    private val mapper: ObjectMapper,
) {
    @Transactional("transactionManager")
    fun create(
        actor: UUID,
        request: CreateEvent,
        key: String?,
    ): EventView {
        if (key == null) return service.create(actor, request)
        if (!key.matches(Regex("[A-Za-z0-9._-]{1,100}"))) throw ValidationException("Некорректный Idempotency-Key")
        val id = "$actor:$key"
        // Serialize only retries of this command; no remote calls are made while holding the lock.
        entityManager
            .createNativeQuery("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
            .setParameter("key", id)
            .singleResult
        val fingerprint =
            MessageDigest
                .getInstance("SHA-256")
                .digest(mapper.writeValueAsBytes(request))
                .joinToString("") { "%02x".format(it) }
        val previous = receipts.findById(id).orElse(null)
        if (previous != null) {
            if (previous.fingerprint != fingerprint) throw ConflictException("Idempotency-Key уже использован для другого запроса", "IDEMPOTENCY_KEY_REUSED")
            return mapper.readValue(previous.response, EventView::class.java)
        }
        val result = service.create(actor, request)
        receipts.save(CommandReceipt(id, fingerprint, mapper.writeValueAsString(result)))
        return result
    }
}
