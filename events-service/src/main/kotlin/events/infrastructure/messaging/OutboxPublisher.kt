package com.example.events.infrastructure.messaging

import com.example.events.infrastructure.persistence.r2dbc.OutboxStore
import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.SmartLifecycle
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import java.time.Instant
import kotlin.random.Random

@Component
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ConditionalOnProperty(name = ["outbox.enabled"], havingValue = "true", matchIfMissing = true)
class OutboxPublisher(
    private val store: OutboxStore,
    private val kafka: KafkaTemplate<String, String>,
    @Value("\${messaging.topic:application-decisions.v1}") private val topic: String,
) : SmartLifecycle {
    private val log = LoggerFactory.getLogger(javaClass)
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sendDispatcher = Dispatchers.IO.limitedParallelism(4)

    @Volatile private var running = false
    private var worker: Job? = null

    override fun start() {
        if (!scope.isActive) scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        running = true
        worker =
            scope.launch {
                while (running) {
                    try {
                        val jobs = store.claim(4)
                        coroutineScope {
                            jobs.forEach { job ->
                                launch {
                                    try {
                                        withTimeout(8_000) {
                                            withContext(sendDispatcher) { kafka.send(topic, job.aggregateId.toString(), job.payload) }.await()
                                            store.delivered(job)
                                        }
                                    } catch (error: CancellationException) {
                                        if (!currentCoroutineContext().isActive) throw error
                                        scheduleRetry(job)
                                    } catch (error: Exception) {
                                        log.warn("Outbox delivery failed: messageId={}, attempt={}", job.id, job.attempts)
                                        scheduleRetry(job)
                                    }
                                }
                            }
                        }
                        delay(if (jobs.isEmpty()) 500 else 50)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        log.warn("Outbox iteration failed: {}", error.javaClass.simpleName)
                        delay(1_000)
                    }
                }
            }
    }

    private suspend fun scheduleRetry(job: com.example.events.infrastructure.persistence.r2dbc.OutboxJob) {
        val seconds = (1L shl job.attempts.coerceAtMost(6)).coerceAtMost(60)
        store.retry(job, Instant.now().plusMillis(seconds * 1000 + Random.nextLong(500)))
    }

    override fun isRunning() = running

    override fun getPhase() = Int.MAX_VALUE - 50

    override fun stop() {
        running = false
        runBlocking {
            if (withTimeoutOrNull(12_000) {
                    worker?.join()
                    true
                } == null
            ) {
                worker?.cancelAndJoin()
            }
        }
        scope.cancel()
    }
}
