package com.aniflow.core.common.platform

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PlatformEventBusAndJobQueueTest {

    @Test
    fun eventBus_emitsAndBuffersRecentEvents() {
        val bus = PlatformEventBus()
        bus.emit(PlatformEvent.AnimeSelected("mal_1", 1, "Cowboy Bebop"))
        bus.emit(PlatformEvent.EpisodeCompleted(1, 1, "Cowboy Bebop", 1, 0.92f))

        assertEquals(2, bus.recentLog.value.size)
        assertTrue(bus.recentLog.value.first() is PlatformEvent.EpisodeCompleted)
    }

    @Test
    fun jobQueue_enforcesIdempotencyRetriesBackoffAndDeadLetter() = runTest {
        val queue = BackgroundJobQueue(maxAttemptsDefault = 3, baseBackoffMs = 1L, maxBackoffMs = 10L)
        val runs = AtomicInteger(0)

        val first = queue.enqueue("MAL_PUSH", "key_1") {
            runs.incrementAndGet()
        }
        val duplicate = queue.enqueue("MAL_PUSH", "key_1") {
            runs.incrementAndGet()
        }
        assertEquals(BackgroundJobStatus.SUCCEEDED, first.status)
        assertEquals(first.jobId, duplicate.jobId)
        assertEquals(1, runs.get())

        val flakyRuns = AtomicInteger(0)
        val recovered = queue.enqueue("MAL_PUSH", "key_flaky") {
            if (flakyRuns.incrementAndGet() < 2) error("Transient HTTP 503")
        }
        assertEquals(BackgroundJobStatus.SUCCEEDED, recovered.status)
        assertEquals(2, recovered.attempts)

        val dead = queue.enqueue("MAL_PUSH", "key_fail", maxAttempts = 2) {
            error("Permanent failure")
        }
        assertEquals(BackgroundJobStatus.DEAD_LETTER, dead.status)
        assertEquals(1, queue.deadLetters.value.size)
        assertTrue(queue.logs.value.isNotEmpty())
        assertEquals(1L, queue.computeBackoffMs(1))
        assertEquals(2L, queue.computeBackoffMs(2))
        assertEquals(4L, queue.computeBackoffMs(3))

        queue.clearDeadLetter(dead.jobId)
        assertTrue(queue.deadLetters.value.isEmpty())
    }
}
