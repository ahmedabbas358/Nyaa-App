package com.aniflow.core.ui.transfer

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.FileProvider
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.common.transfer.ExponentialBackoffPolicy
import com.aniflow.core.common.transfer.LinkKind
import com.aniflow.core.common.transfer.TransferLinkValidator
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.util.PreparedTorrentBatch
import com.aniflow.core.ui.util.RelayDispatchItem
import com.aniflow.core.ui.util.TorrentClientBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

enum class BatchTransferPhase {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED,
    CANCELLED
}

sealed class BatchItemStatus {
    data object Queued : BatchItemStatus()
    data object Fetching : BatchItemStatus()
    data class Retrying(val attempt: Int, val maxAttempts: Int, val delayMs: Long) : BatchItemStatus()
    data class Verified(val fileSizeBytes: Long, val filesInsideCount: Int) : BatchItemStatus()
    data object MagnetReady : BatchItemStatus()
    data class Failed(val reason: String) : BatchItemStatus()
    data object Cancelled : BatchItemStatus()

    val isTerminal: Boolean
        get() = this is Verified || this is MagnetReady || this is Failed || this is Cancelled
}

data class BatchTransferItemState(
    val id: String,
    val index: Int,
    val item: RelayDispatchItem,
    val status: BatchItemStatus = BatchItemStatus.Queued,
    val attempts: Int = 0,
    val cachedFile: File? = null,
    val synthesizedMagnet: String? = null,
    val torrentBytes: ByteArray? = null,
    val contentUri: Uri? = null,
    val relayed: Boolean = false
)

data class BatchTransferSnapshot(
    val batchTitle: String = "",
    val phase: BatchTransferPhase = BatchTransferPhase.IDLE,
    val maxConcurrency: Int = 4,
    val items: List<BatchTransferItemState> = emptyList(),
    val removedDuplicates: Int = 0,
    val rejectedInvalid: Int = 0,
    val bytesTransferred: Long = 0L,
    val estimatedBytesPerSec: Long = 0L,
    val statusMessage: String = ""
) {
    val totalCount: Int get() = items.size
    val completedCount: Int get() = items.count { it.status.isTerminal }
    val verifiedCount: Int get() = items.count { it.status is BatchItemStatus.Verified || it.status is BatchItemStatus.MagnetReady }
    val failedCount: Int get() = items.count { it.status is BatchItemStatus.Failed || it.status is BatchItemStatus.Cancelled }
    val relayedCount: Int get() = items.count { it.relayed }
    val progressFraction: Float
        get() = if (items.isEmpty()) 0f else (completedCount.toFloat() / items.size.toFloat()).coerceIn(0f, 1f)
}

/**
 * Production coroutine-backed batch transfer queue manager with:
 * - Configurable concurrency pool (`Semaphore`)
 * - Validation + automatic deduplication (`TransferLinkValidator`)
 * - Real Pause / Resume gate without discarding completed items
 * - Cancellation support with clean per-item status transitions
 * - Exponential backoff retry + per-request timeout + hedged mirror racing
 * - Targeted Retry Failed / Retry Single Item
 * - Live bytes transferred & estimated throughput (bytes/sec)
 */
class BatchTransferEngine(
    private val scope: CoroutineScope,
    private val backoff: ExponentialBackoffPolicy = ExponentialBackoffPolicy(),
    private val perItemTimeoutMs: Long = 12_000L
) {
    private val _state = MutableStateFlow(BatchTransferSnapshot())
    val state: StateFlow<BatchTransferSnapshot> = _state.asStateFlow()

    private val pauseGate = MutableStateFlow(false)
    private var activeJob: Job? = null
    private val totalBytesCounter = AtomicLong(0L)
    private var runStartElapsedMs: Long = 0L

    fun prepareBatch(
        context: Context,
        batchTitle: String,
        rawItems: List<RelayDispatchItem>,
        maxConcurrency: Int = 4
    ) {
        activeJob?.cancel()
        pauseGate.value = false
        totalBytesCounter.set(0L)

        val activeMirror = runCatching {
            AppBrokerPreferences.getInstance(context).current.nyaaMirrorUrl
        }.getOrDefault("https://nyaa.si/")

        val seenKeys = mutableSetOf<String>()
        val deduped = mutableListOf<BatchTransferItemState>()
        var duplicateCount = 0
        var invalidCount = 0

        rawItems.forEach { item ->
            val torrentValidated = item.torrentUrl?.let {
                TransferLinkValidator.validateAndNormalize(it, activeMirror)
            }
            val magnetValidated = item.magnetUrl?.let {
                TransferLinkValidator.validateAndNormalize(it, activeMirror)
            }
            val primaryValidated = magnetValidated?.takeIf { it.isValid }
                ?: torrentValidated?.takeIf { it.isValid }
                ?: item.infoHash?.takeIf { it.isNotBlank() }?.let {
                    TransferLinkValidator.validateAndNormalize("magnet:?xt=urn:btih:$it", activeMirror)
                }?.takeIf { it.isValid }

            if (primaryValidated == null) {
                invalidCount++
                return@forEach
            }

            val dedupKey = primaryValidated.dedupKey
            if (!seenKeys.add(dedupKey)) {
                duplicateCount++
                return@forEach
            }

            val normalizedItem = item.copy(
                magnetUrl = magnetValidated?.takeIf { it.isValid }?.normalized
                    ?: if (primaryValidated.kind == LinkKind.MAGNET) primaryValidated.normalized else null,
                torrentUrl = torrentValidated?.takeIf { it.isValid }?.normalized
            )
            val idx = deduped.size
            deduped.add(
                BatchTransferItemState(
                    id = "${idx}_${dedupKey.hashCode()}",
                    index = idx,
                    item = normalizedItem,
                    status = BatchItemStatus.Queued
                )
            )
        }

        val cappedConcurrency = maxConcurrency.coerceIn(1, 6)
        _state.value = BatchTransferSnapshot(
            batchTitle = batchTitle,
            phase = if (deduped.isEmpty()) BatchTransferPhase.COMPLETED else BatchTransferPhase.RUNNING,
            maxConcurrency = cappedConcurrency,
            items = deduped,
            removedDuplicates = duplicateCount,
            rejectedInvalid = invalidCount,
            statusMessage = when {
                deduped.isEmpty() -> "No valid links found to prepare"
                duplicateCount > 0 || invalidCount > 0 ->
                    "Preparing ${deduped.size} item(s) (${duplicateCount} dup, ${invalidCount} invalid skipped)…"
                else -> "Preparing ${deduped.size} item(s)…"
            }
        )

        if (deduped.isNotEmpty()) {
            launchWorkers(context.applicationContext, deduped.map { it.id }, cappedConcurrency)
        }
    }

    fun pause() {
        if (_state.value.phase != BatchTransferPhase.RUNNING) return
        pauseGate.value = true
        _state.update {
            it.copy(
                phase = BatchTransferPhase.PAUSED,
                statusMessage = "Paused at ${it.completedCount}/${it.totalCount} — resume anytime"
            )
        }
    }

    fun resume() {
        if (_state.value.phase != BatchTransferPhase.PAUSED) return
        pauseGate.value = false
        _state.update {
            it.copy(
                phase = BatchTransferPhase.RUNNING,
                statusMessage = "Resuming transfer pool (${it.completedCount}/${it.totalCount})…"
            )
        }
    }

    fun cancel() {
        pauseGate.value = false
        activeJob?.cancel()
        activeJob = null
        _state.update { snap ->
            val updated = snap.items.map { entry ->
                if (!entry.status.isTerminal) {
                    entry.copy(status = BatchItemStatus.Cancelled)
                } else entry
            }
            snap.copy(
                phase = BatchTransferPhase.CANCELLED,
                items = updated,
                estimatedBytesPerSec = 0L,
                statusMessage = "Cancelled — ${updated.count { it.status is BatchItemStatus.Verified || it.status is BatchItemStatus.MagnetReady }} ready"
            )
        }
    }

    fun retryFailed(context: Context) {
        val failedIds = _state.value.items
            .filter { it.status is BatchItemStatus.Failed || it.status is BatchItemStatus.Cancelled }
            .map { it.id }
        if (failedIds.isEmpty()) return
        pauseGate.value = false
        _state.update { snap ->
            snap.copy(
                phase = BatchTransferPhase.RUNNING,
                items = snap.items.map { entry ->
                    if (entry.id in failedIds) entry.copy(status = BatchItemStatus.Queued) else entry
                },
                statusMessage = "Retrying ${failedIds.size} item(s)…"
            )
        }
        launchWorkers(context.applicationContext, failedIds, _state.value.maxConcurrency)
    }

    fun retryItem(context: Context, itemId: String) {
        if (_state.value.items.none { it.id == itemId }) return
        pauseGate.value = false
        _state.update { snap ->
            snap.copy(
                phase = BatchTransferPhase.RUNNING,
                items = snap.items.map { entry ->
                    if (entry.id == itemId) entry.copy(status = BatchItemStatus.Queued) else entry
                },
                statusMessage = "Retrying item…"
            )
        }
        launchWorkers(context.applicationContext, listOf(itemId), _state.value.maxConcurrency)
    }

    fun markRelayed(index: Int) {
        _state.update { snap ->
            snap.copy(
                items = snap.items.map { if (it.index == index) it.copy(relayed = true) else it }
            )
        }
    }

    fun markIndicesRelayed(indices: Collection<Int>) {
        val target = indices.toSet()
        if (target.isEmpty()) return
        _state.update { snap ->
            snap.copy(
                items = snap.items.map { if (it.index in target) it.copy(relayed = true) else it }
            )
        }
    }

    fun markAllRelayed() {
        _state.update { snap ->
            snap.copy(items = snap.items.map { it.copy(relayed = true) })
        }
    }

    fun resetRelayed() {
        _state.update { snap ->
            snap.copy(items = snap.items.map { it.copy(relayed = false) })
        }
    }

    fun buildPreparedBatch(): PreparedTorrentBatch {
        val snap = _state.value
        val uris = snap.items.mapNotNull { it.contentUri }
        val filesByTitle = snap.items.mapNotNull { entry ->
            entry.cachedFile?.let { entry.item.title to it }
        }.toMap()
        val filesByIndex = snap.items.mapNotNull { entry ->
            entry.cachedFile?.let { entry.index to it }
        }.toMap()
        val magnetsByTitle = snap.items.mapNotNull { entry ->
            val mag = entry.synthesizedMagnet ?: entry.item.magnetUrl
            mag?.takeIf { it.isNotBlank() }?.let { entry.item.title to it }
        }.toMap()
        val magnetsByIndex = snap.items.mapNotNull { entry ->
            val mag = entry.synthesizedMagnet ?: entry.item.magnetUrl
            mag?.takeIf { it.isNotBlank() }?.let { entry.index to it }
        }.toMap()
        val bytesByUrl = snap.items.mapNotNull { entry ->
            val url = entry.item.torrentUrl
            val bytes = entry.torrentBytes
            if (!url.isNullOrBlank() && bytes != null) url to bytes else null
        }.toMap()

        return PreparedTorrentBatch(
            contentUris = uris,
            filesByTitle = filesByTitle,
            synthesizedMagnetsByTitle = magnetsByTitle,
            torrentBytesByUrl = bytesByUrl,
            successCount = maxOf(uris.size, magnetsByIndex.size),
            totalCount = snap.totalCount,
            filesByIndex = filesByIndex,
            synthesizedMagnetsByIndex = magnetsByIndex
        )
    }

    fun dispose() {
        pauseGate.value = false
        activeJob?.cancel()
        activeJob = null
    }

    private fun launchWorkers(
        appContext: Context,
        targetIds: List<String>,
        concurrency: Int
    ) {
        val cacheDir = File(appContext.cacheDir, "relay_torrents").apply { mkdirs() }
        val semaphore = Semaphore(concurrency.coerceIn(1, 6))
        runStartElapsedMs = SystemClock.elapsedRealtime()

        activeJob = scope.launch {
            try {
                coroutineScope {
                    targetIds.map { id ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                pauseGate.first { !it }
                                processSingleItem(appContext, cacheDir, id)
                            }
                        }
                    }.awaitAll()
                }
                _state.update { snap ->
                    val ready = snap.verifiedCount
                    val failed = snap.failedCount
                    snap.copy(
                        phase = BatchTransferPhase.COMPLETED,
                        estimatedBytesPerSec = 0L,
                        statusMessage = when {
                            failed == 0 && ready > 0 -> "Ready: $ready/${snap.totalCount} verified & enriched"
                            ready > 0 -> "Ready: $ready/${snap.totalCount} • $failed failed"
                            else -> "Could not verify .torrents — magnet links remain available if present"
                        }
                    )
                }
            } catch (_: CancellationException) {
                // Cancellation already reflected cleanly in cancel() / dispose()
            }
        }
    }

    private suspend fun processSingleItem(
        context: Context,
        cacheDir: File,
        itemId: String
    ) {
        val currentEntry = _state.value.items.firstOrNull { it.id == itemId } ?: return
        val item = currentEntry.item
        val resolvedTorrentUrl = item.torrentUrl?.takeIf { it.isNotBlank() }

        if (resolvedTorrentUrl == null) {
            val enrichedMagnet = item.magnetUrl?.let { MagnetBuilder.enrichMagnet(it, item.title) }
            updateItem(itemId) {
                it.copy(
                    status = if (!enrichedMagnet.isNullOrBlank()) {
                        BatchItemStatus.MagnetReady
                    } else {
                        BatchItemStatus.Failed("Missing torrent URL and magnet")
                    },
                    synthesizedMagnet = enrichedMagnet,
                    attempts = 1
                )
            }
            return
        }

        var lastError = "Mirror timeout or invalid .torrent"
        for (attempt in 1..backoff.maxAttempts) {
            pauseGate.first { !it }
            updateItem(itemId) {
                it.copy(status = BatchItemStatus.Fetching, attempts = attempt)
            }

            try {
                val verified = withTimeout(perItemTimeoutMs) {
                    TorrentClientBridge.fetchTorrentBytesVerified(context, resolvedTorrentUrl)
                }
                if (verified != null) {
                    val (bytes, meta) = verified
                    val shortHash = meta.infoHash.take(8).ifBlank { currentEntry.index.toString() }
                    val safeName = sanitizeName(item.title, "ep_${currentEntry.index + 1}").take(80)
                    val outFile = File(cacheDir, "${currentEntry.index + 1}_${shortHash}_$safeName.torrent")
                    FileOutputStream(outFile).use { it.write(bytes) }
                    val contentUri = runCatching {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                    }.getOrNull()
                    val synthesized = if (meta.infoHash.isNotBlank()) {
                        MagnetBuilder.buildEnrichedMagnet(meta.infoHash, item.title, meta.trackers)
                    } else {
                        item.magnetUrl?.let { MagnetBuilder.enrichMagnet(it, item.title) }
                    }

                    val totalBytes = totalBytesCounter.addAndGet(bytes.size.toLong())
                    val elapsedSec = ((SystemClock.elapsedRealtime() - runStartElapsedMs).coerceAtLeast(100L)) / 1000.0
                    val speedBps = (totalBytes / elapsedSec).toLong()

                    _state.update { snap ->
                        val updatedItems = snap.items.map { entry ->
                            if (entry.id == itemId) {
                                entry.copy(
                                    status = BatchItemStatus.Verified(bytes.size.toLong(), meta.files.size),
                                    cachedFile = outFile,
                                    contentUri = contentUri,
                                    torrentBytes = bytes,
                                    synthesizedMagnet = synthesized,
                                    attempts = attempt
                                )
                            } else entry
                        }
                        val readyNow = updatedItems.count { it.status is BatchItemStatus.Verified || it.status is BatchItemStatus.MagnetReady }
                        snap.copy(
                            items = updatedItems,
                            bytesTransferred = totalBytes,
                            estimatedBytesPerSec = speedBps,
                            statusMessage = "Verified $readyNow/${snap.totalCount}: ${item.title}"
                        )
                    }
                    return
                } else {
                    lastError = "Blocked or invalid .torrent response"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message?.take(60) ?: "Network timeout"
            }

            if (attempt < backoff.maxAttempts) {
                val waitMs = backoff.delayForAttempt(attempt - 1)
                updateItem(itemId) {
                    it.copy(status = BatchItemStatus.Retrying(attempt + 1, backoff.maxAttempts, waitMs))
                }
                delay(waitMs)
            }
        }

        // Fallback gracefully to magnet if present; otherwise report exact failure reason
        val fallbackMagnet = item.magnetUrl?.let { MagnetBuilder.enrichMagnet(it, item.title) }
        if (!fallbackMagnet.isNullOrBlank()) {
            updateItem(itemId) {
                it.copy(
                    status = BatchItemStatus.MagnetReady,
                    synthesizedMagnet = fallbackMagnet,
                    attempts = backoff.maxAttempts
                )
            }
        } else {
            updateItem(itemId) {
                it.copy(
                    status = BatchItemStatus.Failed(lastError),
                    attempts = backoff.maxAttempts
                )
            }
        }
    }

    private fun updateItem(itemId: String, transform: (BatchTransferItemState) -> BatchTransferItemState) {
        _state.update { snap ->
            snap.copy(items = snap.items.map { if (it.id == itemId) transform(it) else it })
        }
    }

    private fun sanitizeName(raw: String, fallback: String): String {
        return raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(110)
            .ifBlank { fallback }
    }
}
