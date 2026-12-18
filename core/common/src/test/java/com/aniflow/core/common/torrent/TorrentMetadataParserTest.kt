package com.aniflow.core.common.torrent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class TorrentMetadataParserTest {

    private fun bencodeStr(value: String): ByteArray {
        val raw = value.toByteArray(StandardCharsets.UTF_8)
        return "${raw.size}:".toByteArray(StandardCharsets.US_ASCII) + raw
    }

    private fun bencodeInt(value: Long): ByteArray =
        "i${value}e".toByteArray(StandardCharsets.US_ASCII)

    private fun bencodeDict(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write('d'.code)
        entries.sortedBy { it.first }.forEach { (k, v) ->
            out.write(bencodeStr(k))
            out.write(v)
        }
        out.write('e'.code)
        return out.toByteArray()
    }

    private fun bencodeList(vararg items: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write('l'.code)
        items.forEach { out.write(it) }
        out.write('e'.code)
        return out.toByteArray()
    }

    @Test
    fun parseSingleFileTorrentExtractsExactSha1InfoHashAndSize() {
        val infoDict = bencodeDict(
            "length" to bencodeInt(1_450_000_000L),
            "name" to bencodeStr("[SubsPlease] Frieren - 28 (1080p).mkv"),
            "piece length" to bencodeInt(262_144L),
            "pieces" to bencodeStr("0123456789abcdefghij")
        )
        val expectedHash = MessageDigest.getInstance("SHA-1")
            .digest(infoDict)
            .joinToString("") { "%02x".format(it) }

        val torrentBytes = bencodeDict(
            "announce" to bencodeStr("http://nyaa.tracker.wf:7777/announce"),
            "created by" to bencodeStr("NyaaFlowTest"),
            "info" to infoDict
        )

        assertTrue(TorrentMetadataParser.isValidTorrentBytes(torrentBytes))
        val parsed = TorrentMetadataParser.parse(torrentBytes)

        assertEquals(expectedHash, parsed.infoHash)
        assertEquals("[SubsPlease] Frieren - 28 (1080p).mkv", parsed.name)
        assertEquals(1_450_000_000L, parsed.totalLengthBytes)
        assertEquals(1, parsed.files.size)
        assertEquals("[SubsPlease] Frieren - 28 (1080p).mkv", parsed.files.first().path)
        assertEquals(listOf("http://nyaa.tracker.wf:7777/announce"), parsed.trackers)
        assertEquals("NyaaFlowTest", parsed.createdBy)
    }

    @Test
    fun parseMultiFileTorrentJoinsNestedPathsAndSumsLength() {
        val file1 = bencodeDict(
            "length" to bencodeInt(500_000_000L),
            "path" to bencodeList(bencodeStr("Season 1"), bencodeStr("Episode 01.mkv"))
        )
        val file2 = bencodeDict(
            "length" to bencodeInt(520_000_000L),
            "path" to bencodeList(bencodeStr("Season 1"), bencodeStr("Episode 02.mkv"))
        )
        val infoDict = bencodeDict(
            "files" to bencodeList(file1, file2),
            "name" to bencodeStr("Anime Batch S1"),
            "piece length" to bencodeInt(524_288L),
            "pieces" to bencodeStr("0123456789abcdefghij")
        )
        val torrentBytes = bencodeDict("info" to infoDict)

        val parsed = TorrentMetadataParser.parse(torrentBytes)
        assertEquals("Anime Batch S1", parsed.name)
        assertEquals(2, parsed.files.size)
        assertEquals("Season 1/Episode 01.mkv", parsed.files[0].path)
        assertEquals("Season 1/Episode 02.mkv", parsed.files[1].path)
        assertEquals(1_020_000_000L, parsed.totalLengthBytes)
    }

    @Test
    fun rejectHtmlOrTruncatedPayload() {
        val html = "<!DOCTYPE html><html><title>DDoS-Guard</title></html>".toByteArray(StandardCharsets.UTF_8)
        assertFalse(TorrentMetadataParser.isValidTorrentBytes(html))
        assertFalse(TorrentMetadataParser.isValidTorrentBytes(ByteArray(4)))
    }

    @Test
    fun magnetBuilderExtractsAndEnrichesTrackers() {
        val hash = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678"
        assertEquals(hash, MagnetBuilder.extractInfoHash(hash.uppercase()))

        val magnet = MagnetBuilder.buildEnrichedMagnet(hash, "[Judas] Anime - 01")
        assertTrue(magnet.startsWith("magnet:?xt=urn:btih:$hash"))
        assertTrue(magnet.contains("&dn=%5BJudas%5D"))
        assertTrue(magnet.contains("&tr="))
        assertNotNull(MagnetBuilder.extractInfoHash(magnet))

        val enriched = MagnetBuilder.enrichMagnet("magnet:?xt=urn:btih:$hash", "My Show")
        assertTrue(enriched.contains("&dn=My%20Show"))
        assertTrue(enriched.contains("nyaa.tracker.wf"))
    }
}
