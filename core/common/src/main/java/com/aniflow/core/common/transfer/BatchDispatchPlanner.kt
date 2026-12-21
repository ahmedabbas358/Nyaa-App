package com.aniflow.core.common.transfer

import java.nio.charset.StandardCharsets

/**
 * Single link payload entry used by [BatchDispatchPlanner].
 */
data class BatchPayloadItem(
    val title: String,
    val uri: String,
    val sourceIndex: Int = -1
)

/**
 * Binder-safe batch slice guaranteed to respect both item-count and UTF-8 byte budgets.
 */
data class BatchChunk(
    val index: Int,
    val totalChunks: Int,
    val startOffset: Int,
    val items: List<BatchPayloadItem>,
    val utf8Bytes: Int
) {
    val endOffsetInclusive: Int get() = startOffset + items.size
    val endOffsetExclusive: Int get() = startOffset + items.size
    val displayNumber: Int get() = index + 1
    val rangeLabel: String get() = "${startOffset + 1}–$endOffsetInclusive"
    val sourceIndices: List<Int>
        get() = items.mapIndexed { offset, item ->
            if (item.sourceIndex >= 0) item.sourceIndex else startOffset + offset
        }
}

/**
 * Payload diagnostics helping the UI choose direct intent, compact links, chunking, or `.txt` export.
 */
data class BatchPayloadMetrics(
    val itemCount: Int,
    val utf8Bytes: Int,
    val exceedsIntentSafeLimit: Boolean,
    val exceedsClipboardSafeLimit: Boolean,
    val recommendsCompact: Boolean,
    val recommendsTxtExport: Boolean
)

/**
 * Pure-Kotlin planner preventing Android `TransactionTooLargeException`, silent Intent truncation,
 * and 1DM/ADM/FDM parser drops when transferring large anime selections (50–500+ links).
 */
object BatchDispatchPlanner {

    const val DEFAULT_1DM_CHUNK_ITEMS: Int = 25
    const val MAX_INTENT_TEXT_BYTES: Int = 28_000
    const val ONE_DM_MAX_URL_LIST_BYTES: Int = 42_000
    const val MAX_CLIPBOARD_SAFE_BYTES: Int = 110_000
    const val MAX_MULTI_TORRENT_URIS: Int = 20
    const val AUTO_COMPACT_THRESHOLD_ITEMS: Int = 12
    const val AUTO_COMPACT_THRESHOLD_BYTES: Int = 18_000

    val ONE_DM_PACKAGES: Set<String> = setOf(
        "idm.internet.download.manager.plus",
        "idm.internet.download.manager",
        "idm.internet.download.manager.adm.lite",
        "idm.internet.download.manager.lite"
    )

    fun is1dmPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageName.lowercase() in ONE_DM_PACKAGES
    }

    fun measureUtf8Bytes(uris: List<String>): Int {
        if (uris.isEmpty()) return 0
        var total = 0
        for (i in uris.indices) {
            if (i > 0) total += 1 // '\n'
            total += uris[i].toByteArray(StandardCharsets.UTF_8).size
        }
        return total
    }

    fun analyze(items: List<BatchPayloadItem>): BatchPayloadMetrics {
        val bytes = measureUtf8Bytes(items.map { it.uri })
        return BatchPayloadMetrics(
            itemCount = items.size,
            utf8Bytes = bytes,
            exceedsIntentSafeLimit = bytes > MAX_INTENT_TEXT_BYTES,
            exceedsClipboardSafeLimit = bytes > MAX_CLIPBOARD_SAFE_BYTES,
            recommendsCompact = items.size > AUTO_COMPACT_THRESHOLD_ITEMS || bytes > AUTO_COMPACT_THRESHOLD_BYTES,
            recommendsTxtExport = bytes > MAX_INTENT_TEXT_BYTES * 2 || items.size > 60
        )
    }

    /**
     * Splits [items] into safe chunks where each chunk holds at most [maxItemsPerChunk] entries
     * (when > 0) and at most [maxBytesPerChunk] UTF-8 bytes of newline-joined URIs.
     * Single oversized items are placed alone in their own chunk so nothing is ever dropped.
     */
    fun planChunks(
        items: List<BatchPayloadItem>,
        maxItemsPerChunk: Int = DEFAULT_1DM_CHUNK_ITEMS,
        maxBytesPerChunk: Int = MAX_INTENT_TEXT_BYTES
    ): List<BatchChunk> {
        if (items.isEmpty()) return emptyList()
        val effectiveItemCap = if (maxItemsPerChunk <= 0) Int.MAX_VALUE else maxItemsPerChunk
        val effectiveByteCap = maxBytesPerChunk.coerceAtLeast(1024)

        val rawChunks = mutableListOf<Triple<Int, List<BatchPayloadItem>, Int>>()
        var current = mutableListOf<BatchPayloadItem>()
        var currentBytes = 0
        var currentStart = 0

        for ((idx, item) in items.withIndex()) {
            val itemBytes = item.uri.toByteArray(StandardCharsets.UTF_8).size
            val separatorBytes = if (current.isEmpty()) 0 else 1
            val wouldExceedItems = current.size >= effectiveItemCap
            val wouldExceedBytes = current.isNotEmpty() && (currentBytes + separatorBytes + itemBytes > effectiveByteCap)

            if (wouldExceedItems || wouldExceedBytes) {
                rawChunks.add(Triple(currentStart, current.toList(), currentBytes))
                current = mutableListOf(item)
                currentBytes = itemBytes
                currentStart = idx
            } else {
                current.add(item)
                currentBytes += separatorBytes + itemBytes
            }
        }
        if (current.isNotEmpty()) {
            rawChunks.add(Triple(currentStart, current.toList(), currentBytes))
        }

        val totalChunks = rawChunks.size
        return rawChunks.mapIndexed { chunkIdx, (start, list, bytes) ->
            BatchChunk(
                index = chunkIdx,
                totalChunks = totalChunks,
                startOffset = start,
                items = list,
                utf8Bytes = bytes
            )
        }
    }
}
