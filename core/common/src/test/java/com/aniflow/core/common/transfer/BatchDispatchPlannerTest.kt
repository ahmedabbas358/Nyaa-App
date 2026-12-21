package com.aniflow.core.common.transfer

import com.aniflow.core.common.torrent.MagnetBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchDispatchPlannerTest {

    @Test
    fun is1dmPackage_recognizesAllOfficialPackagesIncludingAdmLite() {
        assertTrue(BatchDispatchPlanner.is1dmPackage("idm.internet.download.manager.plus"))
        assertTrue(BatchDispatchPlanner.is1dmPackage("idm.internet.download.manager"))
        assertTrue(BatchDispatchPlanner.is1dmPackage("idm.internet.download.manager.adm.lite"))
        assertTrue(BatchDispatchPlanner.is1dmPackage("idm.internet.download.manager.lite"))
        assertFalse(BatchDispatchPlanner.is1dmPackage("com.delphicoder.flud"))
        assertFalse(BatchDispatchPlanner.is1dmPackage(null))
        assertFalse(BatchDispatchPlanner.is1dmPackage(""))
    }

    @Test
    fun planChunks_respectsItemCountLimitAndPreservesAllItems() {
        val items = (1..62).map { i ->
            BatchPayloadItem(
                title = "Anime Ep $i",
                uri = "magnet:?xt=urn:btih:${"%040x".format(i)}&dn=Ep$i"
            )
        }
        val chunks = BatchDispatchPlanner.planChunks(items, maxItemsPerChunk = 25)
        assertEquals(3, chunks.size)
        assertEquals(25, chunks[0].items.size)
        assertEquals(25, chunks[1].items.size)
        assertEquals(12, chunks[2].items.size)
        assertEquals("1–25", chunks[0].rangeLabel)
        assertEquals("26–50", chunks[1].rangeLabel)
        assertEquals("51–62", chunks[2].rangeLabel)
        assertEquals(items, chunks.flatMap { it.items })
    }

    @Test
    fun planChunks_splitsByUtf8ByteBudgetEvenWhenItemCountUnlimited() {
        val longTrackers = (1..8).joinToString("") { "&tr=udp%3A%2F%2Ftracker$it.example.org%3A1337%2Fannounce" }
        val items = (1..120).map { i ->
            BatchPayloadItem(
                title = "حلقة أنمي طويلة جداً رقم $i",
                uri = "magnet:?xt=urn:btih:${"%040x".format(i)}&dn=Show+$i$longTrackers"
            )
        }
        val chunks = BatchDispatchPlanner.planChunks(
            items = items,
            maxItemsPerChunk = 0, // unlimited count, byte budget must still protect Binder!
            maxBytesPerChunk = BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES
        )
        assertTrue("Should split oversized payload into multiple chunks", chunks.size >= 2)
        for (chunk in chunks) {
            assertTrue(
                "Chunk ${chunk.displayNumber} (${chunk.utf8Bytes}B) exceeded budget",
                chunk.utf8Bytes <= BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES
            )
        }
        assertEquals(items.size, chunks.sumOf { it.items.size })
    }

    @Test
    fun compactMagnet_dramaticallyShrinksPayloadAndPreservesHash() {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val title = "[SubsPlease] Really Long Season Title Name Here - 12 (1080p) [ABCDEF12].mkv"
        val full = MagnetBuilder.buildEnrichedMagnet(
            infoHash = hash,
            title = title,
            extraTrackers = listOf(
                "udp://extra1.example.com:6969/announce",
                "udp://extra2.example.com:6969/announce",
                "udp://extra3.example.com:6969/announce"
            )
        )
        val compact = MagnetBuilder.compactMagnet(full, fallbackTitle = title, maxTrackers = 2)
        assertEquals(hash, MagnetBuilder.extractInfoHash(compact))
        assertTrue("Compact magnet should be significantly smaller (full=${full.length}, compact=${compact.length})", compact.length < full.length * 0.55)

        val bare = MagnetBuilder.compactMagnet(full, fallbackTitle = title, maxTrackers = 0, includeDisplayName = false)
        assertEquals("magnet:?xt=urn:btih:$hash", bare)
    }

    @Test
    fun analyze_flagsLargePayloadsForCompactAndTxtExport() {
        val items = (1..80).map { i ->
            val full = MagnetBuilder.buildEnrichedMagnet("%040x".format(i), "Long Anime Title Episode $i [1080p]")
            BatchPayloadItem("Ep $i", full)
        }
        val metrics = BatchDispatchPlanner.analyze(items)
        assertEquals(80, metrics.itemCount)
        assertTrue(metrics.recommendsCompact)
        assertTrue(metrics.exceedsIntentSafeLimit)
        assertTrue(metrics.recommendsTxtExport)
    }

    @Test
    fun planChunks_preservesSparseSourceIndicesAnd1dmBudgetHeadroom() {
        val items = listOf(0, 1, 3, 5, 6, 8).map { origIdx ->
            BatchPayloadItem(
                title = "Ep ${origIdx + 1}",
                uri = "magnet:?xt=urn:btih:${"%040x".format(origIdx + 1)}",
                sourceIndex = origIdx
            )
        }
        val chunks = BatchDispatchPlanner.planChunks(items, maxItemsPerChunk = 4)
        assertEquals(2, chunks.size)
        assertEquals(listOf(0, 1, 3, 5), chunks[0].sourceIndices)
        assertEquals(listOf(6, 8), chunks[1].sourceIndices)
        assertTrue(BatchDispatchPlanner.ONE_DM_MAX_URL_LIST_BYTES > BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES)
    }
}
