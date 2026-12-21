package com.aniflow.core.common.torrent

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Represents a single file inside a parsed `.torrent` archive.
 */
data class TorrentFileEntry(
    val path: String,
    val lengthBytes: Long
)

/**
 * Structured metadata decoded directly from bencoded `.torrent` bytes.
 */
data class ParsedTorrentMetadata(
    val infoHash: String,
    val name: String,
    val totalLengthBytes: Long,
    val files: List<TorrentFileEntry>,
    val trackers: List<String>,
    val comment: String? = null,
    val createdBy: String? = null,
    val creationDateEpochSeconds: Long? = null
)

/**
 * Pure Kotlin bencode `.torrent` parser and validator.
 * Rejects HTML error/DDoS-Guard responses and extracts exact SHA-1 infoHash + file tree.
 */
object TorrentMetadataParser {

    fun isValidTorrentBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 16 || bytes[0].toInt().toChar() != 'd') return false
        return runCatching { parse(bytes) }.isSuccess
    }

    fun parse(bytes: ByteArray): ParsedTorrentMetadata {
        require(bytes.isNotEmpty() && bytes[0].toInt().toChar() == 'd') {
            "Not a bencoded torrent dictionary"
        }
        val cursor = BencodeCursor(bytes)
        val root = cursor.readDict(captureInfoRange = true)
        val infoRange = cursor.infoByteRange
            ?: throw IllegalArgumentException("Missing 'info' dictionary in torrent payload")

        val infoBytes = bytes.copyOfRange(infoRange.first, infoRange.second)
        val digest = MessageDigest.getInstance("SHA-1").digest(infoBytes)
        val infoHash = digest.joinToString("") { "%02x".format(it) }

        val infoMap = root["info"] as? Map<*, *>
            ?: throw IllegalArgumentException("Invalid 'info' dictionary")
        val name = (infoMap["name.utf-8"] as? ByteArray ?: infoMap["name"] as? ByteArray)
            ?.toString(StandardCharsets.UTF_8)
            ?.ifBlank { null }
            ?: infoHash

        val multiFiles = infoMap["files"] as? List<*>
        val files = if (multiFiles != null) {
            multiFiles.mapNotNull { entry ->
                val dict = entry as? Map<*, *> ?: return@mapNotNull null
                val len = (dict["length"] as? Long) ?: 0L
                val pathParts = ((dict["path.utf-8"] as? List<*>) ?: (dict["path"] as? List<*>))
                    ?.mapNotNull { (it as? ByteArray)?.toString(StandardCharsets.UTF_8) }
                    .orEmpty()
                val joined = pathParts.joinToString("/").ifBlank { name }
                TorrentFileEntry(path = joined, lengthBytes = len)
            }
        } else {
            val singleLen = (infoMap["length"] as? Long) ?: 0L
            listOf(TorrentFileEntry(path = name, lengthBytes = singleLen))
        }

        val totalLen = files.sumOf { it.lengthBytes }.takeIf { it > 0L }
            ?: (infoMap["length"] as? Long ?: 0L)

        val trackers = linkedSetOf<String>()
        (root["announce"] as? ByteArray)?.toString(StandardCharsets.UTF_8)
            ?.trim()?.takeIf { it.isNotBlank() }?.let { trackers.add(it) }
        (root["announce-list"] as? List<*>)?.forEach { tier ->
            (tier as? List<*>)?.forEach { tracker ->
                (tracker as? ByteArray)?.toString(StandardCharsets.UTF_8)
                    ?.trim()?.takeIf { it.isNotBlank() }?.let { trackers.add(it) }
            }
        }

        val comment = (root["comment.utf-8"] as? ByteArray ?: root["comment"] as? ByteArray)
            ?.toString(StandardCharsets.UTF_8)?.trim()?.ifBlank { null }
        val createdBy = (root["created by"] as? ByteArray)
            ?.toString(StandardCharsets.UTF_8)?.trim()?.ifBlank { null }
        val creationDate = root["creation date"] as? Long

        return ParsedTorrentMetadata(
            infoHash = infoHash,
            name = name,
            totalLengthBytes = totalLen,
            files = files,
            trackers = trackers.toList(),
            comment = comment,
            createdBy = createdBy,
            creationDateEpochSeconds = creationDate
        )
    }

    private class BencodeCursor(private val data: ByteArray) {
        private var pos: Int = 0
        var infoByteRange: Pair<Int, Int>? = null
            private set

        fun readAny(): Any {
            if (pos >= data.size) throw IllegalArgumentException("Unexpected end of bencode stream")
            return when (val ch = data[pos].toInt().toChar()) {
                'i' -> readInt()
                'l' -> readList()
                'd' -> readDict(captureInfoRange = false)
                in '0'..'9' -> readBytes()
                else -> throw IllegalArgumentException("Unexpected bencode token '$ch' at $pos")
            }
        }

        private fun readInt(): Long {
            pos++ // skip 'i'
            val end = findByte('e'.code.toByte())
            val numStr = String(data, pos, end - pos, StandardCharsets.US_ASCII)
            pos = end + 1
            return numStr.toLong()
        }

        private fun readBytes(): ByteArray {
            val colon = findByte(':'.code.toByte())
            val len = String(data, pos, colon - pos, StandardCharsets.US_ASCII).toInt()
            val start = colon + 1
            val end = start + len
            if (len < 0 || end > data.size) {
                throw IllegalArgumentException("Invalid bencode string length $len at $pos")
            }
            pos = end
            return data.copyOfRange(start, end)
        }

        private fun readList(): List<Any> {
            pos++ // skip 'l'
            val list = mutableListOf<Any>()
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                list.add(readAny())
            }
            if (pos >= data.size) throw IllegalArgumentException("Unterminated bencode list")
            pos++ // skip 'e'
            return list
        }

        fun readDict(captureInfoRange: Boolean): Map<String, Any> {
            pos++ // skip 'd'
            val map = linkedMapOf<String, Any>()
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                val key = readBytes().toString(StandardCharsets.UTF_8)
                val valStart = pos
                val value = readAny()
                val valEnd = pos
                if (captureInfoRange && key == "info") {
                    infoByteRange = valStart to valEnd
                }
                map[key] = value
            }
            if (pos >= data.size) throw IllegalArgumentException("Unterminated bencode dict")
            pos++ // skip 'e'
            return map
        }

        private fun findByte(target: Byte): Int {
            var idx = pos
            while (idx < data.size) {
                if (data[idx] == target) return idx
                idx++
            }
            throw IllegalArgumentException("Expected byte '${target.toInt().toChar()}' from $pos")
        }
    }
}

/**
 * Builds properly URL-encoded BitTorrent magnet URIs enriched with public anime trackers.
 */
object MagnetBuilder {

    val DEFAULT_ANIME_TRACKERS: List<String> = listOf(
        "http://nyaa.tracker.wf:7777/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.demonii.com:1337/announce"
    )

    val COMPACT_ANIME_TRACKERS: List<String> = listOf(
        "http://nyaa.tracker.wf:7777/announce",
        "udp://tracker.opentrackr.org:1337/announce"
    )

    private val BTIH_REGEX = Regex("""xt=urn:btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE)
    private val DN_REGEX = Regex("""[?&]dn=([^&]+)""", RegexOption.IGNORE_CASE)

    fun extractInfoHash(magnetOrHash: String): String? {
        val trimmed = magnetOrHash.trim()
        if (trimmed.matches(Regex("^[a-fA-F0-9]{40}$"))) return trimmed.lowercase()
        if (trimmed.matches(Regex("^[a-zA-Z2-7]{32}$"))) return trimmed.uppercase()
        return BTIH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    /**
     * Produces a minimal Binder/1DM-friendly magnet URI that cuts payload size by ~65-75%
     * so large anime batches (50-200+ episodes) never hit Android Binder or Intent truncation limits.
     */
    fun compactMagnet(
        rawMagnet: String,
        fallbackTitle: String? = null,
        maxTrackers: Int = 2,
        includeDisplayName: Boolean = true,
        maxDisplayNameChars: Int = 64
    ): String {
        val trimmed = rawMagnet.trim()
        val hash = extractInfoHash(trimmed) ?: return trimmed
        val sb = StringBuilder("magnet:?xt=urn:btih:").append(hash.lowercase())
        if (includeDisplayName) {
            val rawDn = DN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            val display = if (!rawDn.isNullOrBlank()) {
                rawDn.take(maxDisplayNameChars * 2)
            } else {
                fallbackTitle?.trim()?.take(maxDisplayNameChars)?.takeIf { it.isNotBlank() }?.let {
                    URLEncoder.encode(it, StandardCharsets.UTF_8.name()).replace("+", "%20")
                }
            }
            if (!display.isNullOrBlank()) {
                sb.append("&dn=").append(display)
            }
        }
        if (maxTrackers > 0) {
            COMPACT_ANIME_TRACKERS.take(maxTrackers).forEach { tr ->
                sb.append("&tr=").append(URLEncoder.encode(tr, StandardCharsets.UTF_8.name()))
            }
        }
        return sb.toString()
    }

    fun buildEnrichedMagnet(
        infoHash: String,
        title: String? = null,
        extraTrackers: List<String> = emptyList()
    ): String {
        val cleanHash = extractInfoHash(infoHash) ?: infoHash.trim()
        val sb = StringBuilder("magnet:?xt=urn:btih:").append(cleanHash)
        if (!title.isNullOrBlank()) {
            val encodedName = URLEncoder.encode(title.trim(), StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            sb.append("&dn=").append(encodedName)
        }
        val allTrackers = (extraTrackers + DEFAULT_ANIME_TRACKERS)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        for (tr in allTrackers) {
            val encodedTr = URLEncoder.encode(tr, StandardCharsets.UTF_8.name())
            sb.append("&tr=").append(encodedTr)
        }
        return sb.toString()
    }

    fun enrichMagnet(rawMagnet: String, fallbackTitle: String? = null): String {
        val trimmed = rawMagnet.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) {
            val hash = extractInfoHash(trimmed) ?: return trimmed
            return buildEnrichedMagnet(hash, fallbackTitle)
        }
        val sb = StringBuilder(trimmed)
        if (!trimmed.contains("&dn=", ignoreCase = true) && !trimmed.contains("?dn=", ignoreCase = true)) {
            if (!fallbackTitle.isNullOrBlank()) {
                val encodedName = URLEncoder.encode(fallbackTitle.trim(), StandardCharsets.UTF_8.name())
                    .replace("+", "%20")
                sb.append("&dn=").append(encodedName)
            }
        }
        val existingLower = sb.toString().lowercase()
        for (tr in DEFAULT_ANIME_TRACKERS) {
            val encodedTr = URLEncoder.encode(tr, StandardCharsets.UTF_8.name())
            if (!existingLower.contains(encodedTr.lowercase()) && !existingLower.contains(tr.lowercase())) {
                sb.append("&tr=").append(encodedTr)
            }
        }
        return sb.toString()
    }
}
