package com.aniflow.core.common.platform

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.pow

/**
 * Typed domain event system decoupling UI, indexers, download engine, media scanner, player, and MAL sync.
 */
sealed interface PlatformEvent {
    val eventId: String
    val timestampMs: Long

    data class AnimeSelected(
        val internalAnimeId: String,
        val malId: Int?,
        val title: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class AnimeMetadataUpdated(
        val internalAnimeId: String,
        val malId: Int?,
        val source: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class NyaaSearchRequested(
        val query: String,
        val categoryCode: String,
        val filterMode: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class ReleaseMatched(
        val internalAnimeId: String,
        val releaseId: String,
        val confidenceName: String,
        val score: Int,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class DownloadCreated(
        val taskId: String,
        val infoHash: String?,
        val title: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class DownloadProgressUpdated(
        val taskId: String,
        val progress: Float,
        val speedBps: Long,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class DownloadCompleted(
        val taskId: String,
        val infoHash: String?,
        val title: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class MediaFileDetected(
        val uriString: String,
        val fileName: String,
        val sizeBytes: Long,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class EpisodeMapped(
        val internalAnimeId: String,
        val episodeNumber: Int,
        val uriString: String,
        val isManualOverride: Boolean = false,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class PlaybackStarted(
        val mediaKey: String,
        val anilistId: Int?,
        val malId: Int?,
        val episodeNumber: Int,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class PlaybackPaused(
        val mediaKey: String,
        val positionMs: Long,
        val durationMs: Long,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class EpisodeCompleted(
        val anilistId: Int?,
        val malId: Int?,
        val title: String,
        val episodeNumber: Int,
        val completedPercent: Float,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class MalSyncRequested(
        val direction: String,
        val idempotencyKey: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent

    data class MalSyncCompleted(
        val pulledCount: Int,
        val pushedCount: Int,
        val failedCount: Int,
        val message: String,
        override val eventId: String = UUID.randomUUID().toString(),
        override val timestampMs: Long = System.currentTimeMillis()
    ) : PlatformEvent
}

/**
 * Process-wide decoupled event bus with bounded replay buffer for diagnostics & listeners.
 */
class PlatformEventBus(
    extraBufferCapacity: Int = 128,
    replay: Int = 16
) {
    private val _events = MutableSharedFlow<PlatformEvent>(
        replay = replay,
        extraBufferCapacity = extraBufferCapacity
    )
    val events: SharedFlow<PlatformEvent> = _events.asSharedFlow()

    private val _recentLog = MutableStateFlow<List<PlatformEvent>>(emptyList())
    val recentLog: StateFlow<List<PlatformEvent>> = _recentLog.asStateFlow()

    fun emit(event: PlatformEvent) {
        _events.tryEmit(event)
        val updated = (listOf(event) + _recentLog.value).take(100)
        _recentLog.value = updated
    }

    companion object {
        val shared: PlatformEventBus by lazy { PlatformEventBus() }
    }
}

enum class BackgroundJobStatus {
    QUEUED,
    RUNNING,
    RETRYING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    DEAD_LETTER
}

data class BackgroundJobRecord(
    val jobId: String,
    val idempotencyKey: String,
    val jobType: String,
    val status: BackgroundJobStatus,
    val attempts: Int = 0,
    val maxAttempts: Int = 3,
    val lastError: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class BackgroundJobLogEntry(
    val timestampMs: Long,
    val jobId: String,
    val jobType: String,
    val level: String,
    val message: String
)

/**
 * Thread-safe background job queue with:
 * - Idempotency keys (prevents duplicate execution of identical sync/organize requests)
 * - Retry with exponential backoff + jitter cap
 * - Dead-letter queue (DLQ) after maxAttempts exhausted
 * - Cancellation support & bounded diagnostic log
 */
class BackgroundJobQueue(
    private val maxAttemptsDefault: Int = 3,
    private val baseBackoffMs: Long = 500L,
    private val maxBackoffMs: Long = 30_000L
) {
    private val mutex = Mutex()
    private val records = LinkedHashMap<String, BackgroundJobRecord>()
    private val completedIdempotencyKeys = ConcurrentHashMap.newKeySet<String>()
    private val activeIdempotencyKeys = ConcurrentHashMap<String, String>()
    private val deadLetterQueue = MutableStateFlow<List<BackgroundJobRecord>>(emptyList())
    private val jobLogs = MutableStateFlow<List<BackgroundJobLogEntry>>(emptyList())
    private val jobsSnapshot = MutableStateFlow<List<BackgroundJobRecord>>(emptyList())

    val jobs: StateFlow<List<BackgroundJobRecord>> = jobsSnapshot.asStateFlow()
    val deadLetters: StateFlow<List<BackgroundJobRecord>> = deadLetterQueue.asStateFlow()
    val logs: StateFlow<List<BackgroundJobLogEntry>> = jobLogs.asStateFlow()

    suspend fun enqueue(
        jobType: String,
        idempotencyKey: String,
        maxAttempts: Int = maxAttemptsDefault,
        allowReplayIfCompleted: Boolean = false,
        block: suspend () -> Unit
    ): BackgroundJobRecord {
        if (!allowReplayIfCompleted && completedIdempotencyKeys.contains(idempotencyKey)) {
            val existing = mutex.withLock { records.values.lastOrNull { it.idempotencyKey == idempotencyKey } }
            if (existing != null) return existing
        }
        val activeId = activeIdempotencyKeys[idempotencyKey]
        if (activeId != null) {
            mutex.withLock { records[activeId] }?.let { return it }
        }

        val jobId = "job_${UUID.randomUUID().toString().take(12)}"
        var record = BackgroundJobRecord(
            jobId = jobId,
            idempotencyKey = idempotencyKey,
            jobType = jobType,
            status = BackgroundJobStatus.QUEUED,
            maxAttempts = maxAttempts.coerceAtLeast(1)
        )
        activeIdempotencyKeys[idempotencyKey] = jobId
        updateRecord(record)
        appendLog(jobId, jobType, "INFO", "Enqueued (key=$idempotencyKey)")

        try {
            var attempt = 0
            while (attempt < record.maxAttempts) {
                attempt++
                record = record.copy(
                    status = if (attempt == 1) BackgroundJobStatus.RUNNING else BackgroundJobStatus.RETRYING,
                    attempts = attempt,
                    updatedAtMs = System.currentTimeMillis()
                )
                updateRecord(record)
                try {
                    block()
                    record = record.copy(
                        status = BackgroundJobStatus.SUCCEEDED,
                        lastError = null,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    completedIdempotencyKeys.add(idempotencyKey)
                    updateRecord(record)
                    appendLog(jobId, jobType, "INFO", "Succeeded on attempt $attempt")
                    return record
                } catch (ce: CancellationException) {
                    record = record.copy(
                        status = BackgroundJobStatus.CANCELLED,
                        lastError = "Cancelled",
                        updatedAtMs = System.currentTimeMillis()
                    )
                    updateRecord(record)
                    appendLog(jobId, jobType, "WARN", "Cancelled on attempt $attempt")
                    throw ce
                } catch (e: Exception) {
                    val safeMsg = e.message?.take(200) ?: e::class.simpleName.orEmpty()
                    if (attempt >= record.maxAttempts) {
                        record = record.copy(
                            status = BackgroundJobStatus.DEAD_LETTER,
                            lastError = safeMsg,
                            updatedAtMs = System.currentTimeMillis()
                        )
                        updateRecord(record)
                        deadLetterQueue.value = (listOf(record) + deadLetterQueue.value).take(50)
                        appendLog(jobId, jobType, "ERROR", "Moved to DLQ after $attempt attempts: $safeMsg")
                        return record
                    }
                    val backoff = computeBackoffMs(attempt)
                    record = record.copy(
                        status = BackgroundJobStatus.RETRYING,
                        lastError = safeMsg,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    updateRecord(record)
                    appendLog(jobId, jobType, "WARN", "Attempt $attempt failed ($safeMsg); retrying in ${backoff}ms")
                    delay(backoff)
                }
            }
            return record
        } finally {
            activeIdempotencyKeys.remove(idempotencyKey, jobId)
        }
    }

    fun launchEnqueue(
        scope: CoroutineScope,
        jobType: String,
        idempotencyKey: String,
        maxAttempts: Int = maxAttemptsDefault,
        block: suspend () -> Unit
    ) {
        scope.launch {
            enqueue(jobType = jobType, idempotencyKey = idempotencyKey, maxAttempts = maxAttempts, block = block)
        }
    }

    fun computeBackoffMs(attempt: Int): Long {
        val exp = baseBackoffMs * 2.0.pow((attempt - 1).coerceAtLeast(0).toDouble())
        return min(exp.toLong(), maxBackoffMs)
    }

    suspend fun clearDeadLetter(jobId: String) {
        deadLetterQueue.value = deadLetterQueue.value.filterNot { it.jobId == jobId }
        mutex.withLock {
            records[jobId]?.let { completedIdempotencyKeys.remove(it.idempotencyKey) }
        }
    }

    private suspend fun updateRecord(record: BackgroundJobRecord) {
        mutex.withLock {
            records[record.jobId] = record
            if (records.size > 150) {
                val oldestKey = records.keys.firstOrNull()
                if (oldestKey != null) records.remove(oldestKey)
            }
            jobsSnapshot.value = records.values.reversed()
        }
    }

    private fun appendLog(jobId: String, jobType: String, level: String, message: String) {
        val entry = BackgroundJobLogEntry(
            timestampMs = System.currentTimeMillis(),
            jobId = jobId,
            jobType = jobType,
            level = level,
            message = message
        )
        jobLogs.value = (listOf(entry) + jobLogs.value).take(200)
    }

    companion object {
        val shared: BackgroundJobQueue by lazy { BackgroundJobQueue() }
    }
}
