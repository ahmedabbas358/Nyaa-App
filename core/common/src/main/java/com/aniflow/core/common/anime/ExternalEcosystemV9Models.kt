package com.aniflow.core.common.anime

import com.aniflow.core.common.torrent.RemoteServerType
import com.aniflow.core.common.torrent.RemoteTorrentItem
import com.aniflow.core.common.torrent.RemoteTorrentStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

private val v9Json = Json { ignoreUnknownKeys = true; isLenient = true }

// ---- 1. AnimeTosho Live Feed (DDL & Extracted Subtitles) ----

data class AnimeToshoAttachment(
    val url: String,
    val label: String,
    val sizeBytes: Long? = null
)

data class AnimeToshoEntry(
    val id: Long,
    val title: String,
    val infoHash: String?,
    val nyaaId: Long?,
    val linkUrl: String,
    val torrentUrl: String?,
    val magnetUri: String?,
    val nzbUrl: String?,
    val totalSizeBytes: Long,
    val seeders: Int,
    val leechers: Int,
    val subtitleAttachments: List<AnimeToshoAttachment> = emptyList()
)

object AnimeToshoJsonParser {
    fun parseEntries(rawJson: String?): List<AnimeToshoEntry> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = v9Json.parseToJsonElement(rawJson) as? JsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val link = obj["link"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "https://animetosho.org/view/$id"

                val attachments = mutableListOf<AnimeToshoAttachment>()
                val rawAttachments = obj["attachments"] as? JsonArray
                if (rawAttachments != null) {
                    for (attEl: JsonElement in rawAttachments) {
                        val att = attEl as? JsonObject ?: continue
                        val url = att["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
                        val name = att["name"]?.jsonPrimitive?.contentOrNull?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?: att["type"]?.jsonPrimitive?.contentOrNull?.trim()
                            ?: "Subtitles"
                        val size = att["size"]?.jsonPrimitive?.longOrNull
                        attachments += AnimeToshoAttachment(url = url, label = name, sizeBytes = size)
                    }
                }
                obj["attachment_url"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() && attachments.none { a -> a.url == it } }
                    ?.let { url ->
                        attachments += AnimeToshoAttachment(url = url, label = "Extracted Subtitles (.7z/.srt)")
                    }

                AnimeToshoEntry(
                    id = id,
                    title = title,
                    infoHash = obj["info_hash"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() },
                    nyaaId = obj["nyaa_id"]?.jsonPrimitive?.longOrNull,
                    linkUrl = link,
                    torrentUrl = obj["torrent_url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() },
                    magnetUri = obj["magnet_uri"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() },
                    nzbUrl = obj["nzb_url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() },
                    totalSizeBytes = obj["total_size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    seeders = obj["seeders"]?.jsonPrimitive?.intOrNull ?: 0,
                    leechers = obj["leechers"]?.jsonPrimitive?.intOrNull ?: 0,
                    subtitleAttachments = attachments
                )
            }
        }.getOrDefault(emptyList())
    }
}

// ---- 2. trace.moe Visual Anime Search ----

data class TraceMoeMatch(
    val anilistId: Int,
    val malId: Int?,
    val titleNative: String?,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val episodeLabel: String?,
    val fromSec: Double,
    val toSec: Double,
    val similarity: Double,
    val previewImageUrl: String?,
    val isAdult: Boolean = false
) {
    val displayTitle: String
        get() = titleEnglish?.takeIf { it.isNotBlank() }
            ?: titleRomaji?.takeIf { it.isNotBlank() }
            ?: titleNative?.takeIf { it.isNotBlank() }
            ?: "Anime #$anilistId"

    val formattedTimestamp: String
        get() {
            val total = fromSec.toLong().coerceAtLeast(0L)
            val m = total / 60L
            val s = total % 60L
            return String.format(Locale.US, "%02d:%02d", m, s)
        }
}

object TraceMoeJsonParser {
    fun parseMatches(rawJson: String?): List<TraceMoeMatch> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = v9Json.parseToJsonElement(rawJson).jsonObject
            val arr = root["result"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val anilistObj = obj["anilist"] as? JsonObject ?: return@mapNotNull null
                val alId = anilistObj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val malId = anilistObj["idMal"]?.jsonPrimitive?.intOrNull
                val isAdult = anilistObj["isAdult"]?.jsonPrimitive?.booleanOrNull == true
                val titleObj = anilistObj["title"] as? JsonObject
                val native = titleObj?.get("native")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val romaji = titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val english = titleObj?.get("english")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val epLabel = obj["episode"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
                val fromSec = obj["from"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val toSec = obj["to"]?.jsonPrimitive?.doubleOrNull ?: fromSec
                val sim = obj["similarity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val img = obj["image"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                TraceMoeMatch(
                    anilistId = alId,
                    malId = malId,
                    titleNative = native,
                    titleRomaji = romaji,
                    titleEnglish = english,
                    episodeLabel = epLabel,
                    fromSec = fromSec,
                    toSec = toSec,
                    similarity = sim,
                    previewImageUrl = img,
                    isAdult = isAdult
                )
            }
                .filterNot { it.isAdult }
                .sortedByDescending { it.similarity }
                .distinctBy { "${it.anilistId}_${it.episodeLabel.orEmpty()}" }
        }.getOrDefault(emptyList())
    }
}

// ---- 3. Search Omnibox Command Shortcuts ----

sealed class SearchOmniboxCommand {
    data class FilterUploader(val uploader: String) : SearchOmniboxCommand()
    data class FilterGenre(val genre: String) : SearchOmniboxCommand()
    data class JumpAniListId(val anilistId: Int) : SearchOmniboxCommand()
    data class JumpMalId(val malId: Int) : SearchOmniboxCommand()
}

object SearchOmniboxParser {
    private val uploaderAtRegex = Regex("""^@([A-Za-z0-9_.\-]{2,40})$""")
    private val uploaderUserRegex = Regex("""^user:([A-Za-z0-9_.\-]{2,40})$""", RegexOption.IGNORE_CASE)
    private val genreHashRegex = Regex("""^#([A-Za-z0-9_\-]{2,32})$""")
    private val anilistRegex = Regex("""^(?:al|anilist):(\d{1,9})$""", RegexOption.IGNORE_CASE)
    private val malRegex = Regex("""^mal:(\d{1,9})$""", RegexOption.IGNORE_CASE)

    fun parse(query: String?): SearchOmniboxCommand? {
        val clean = query?.trim().orEmpty()
        if (clean.isEmpty()) return null
        uploaderAtRegex.matchEntire(clean)?.let {
            return SearchOmniboxCommand.FilterUploader(it.groupValues[1])
        }
        uploaderUserRegex.matchEntire(clean)?.let {
            return SearchOmniboxCommand.FilterUploader(it.groupValues[1])
        }
        genreHashRegex.matchEntire(clean)?.let {
            val formatted = it.groupValues[1]
                .replace('_', ' ')
                .split(' ')
                .filter { w -> w.isNotBlank() }
                .joinToString(" ") { w ->
                    w.split('-').joinToString("-") { seg ->
                        seg.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                    }
                }
            if (formatted.isNotBlank()) return SearchOmniboxCommand.FilterGenre(formatted)
        }
        anilistRegex.matchEntire(clean)?.let {
            val id = it.groupValues[1].toIntOrNull()
            if (id != null && id > 0) return SearchOmniboxCommand.JumpAniListId(id)
        }
        malRegex.matchEntire(clean)?.let {
            val id = it.groupValues[1].toIntOrNull()
            if (id != null && id > 0) return SearchOmniboxCommand.JumpMalId(id)
        }
        return null
    }
}

/**
 * Formats anime episode filenames into a clean canonical naming convention:
 * `<Clean Anime Name> - S<XX>E<YY>.<ext>`
 */
object CanonicalAnimeFilenameFormatter {
    private val illegalCharsRegex = Regex("""[\\/:*?"<>|]+""")
    private val whitespaceRegex = Regex("""\s+""")

    fun formatCanonicalName(
        rawTitle: String,
        seasonNumber: Int?,
        episodeNumber: Int?,
        extension: String = "mkv"
    ): String {
        val cleanTitle = rawTitle
            .replace(illegalCharsRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
            .trimEnd('.', ' ')
            .ifBlank { "Anime" }
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "mkv" }
        val s = (seasonNumber ?: 1).coerceIn(1, 99)
        return if (episodeNumber != null && episodeNumber > 0) {
            val sStr = String.format(Locale.US, "%02d", s)
            val eStr = String.format(Locale.US, "%02d", episodeNumber)
            "$cleanTitle - S${sStr}E${eStr}.$cleanExt"
        } else {
            "$cleanTitle.$cleanExt"
        }
    }
}

// ---- 4. SRT / WebVTT Subtitle Time Shifter ----

object SubtitleTimeShifter {
    private val srtCueRegex = Regex(
        """(\d{2}:\d{2}:\d{2},\d{3})(\s*-->\s*)(\d{2}:\d{2}:\d{2},\d{3})"""
    )
    private val vttCueRegex = Regex(
        """((?:\d{2}:)?\d{2}:\d{2}\.\d{3})(\s*-->\s*)((?:\d{2}:)?\d{2}:\d{2}\.\d{3})"""
    )

    fun shiftSubtitles(rawContent: String, offsetMs: Long): String {
        if (offsetMs == 0L || rawContent.isEmpty()) return rawContent
        var result = srtCueRegex.replace(rawContent) { m ->
            val start = formatTimestamp(parseTimestampMs(m.groupValues[1]) + offsetMs, ',', true)
            val end = formatTimestamp(parseTimestampMs(m.groupValues[3]) + offsetMs, ',', true)
            "$start${m.groupValues[2]}$end"
        }
        result = vttCueRegex.replace(result) { m ->
            val hasHours = m.groupValues[1].count { it == ':' } == 2 || m.groupValues[3].count { it == ':' } == 2
            val start = formatTimestamp(parseTimestampMs(m.groupValues[1]) + offsetMs, '.', hasHours)
            val end = formatTimestamp(parseTimestampMs(m.groupValues[3]) + offsetMs, '.', hasHours)
            "$start${m.groupValues[2]}$end"
        }
        return result
    }

    private fun parseTimestampMs(raw: String): Long {
        val normalized = raw.replace(',', '.')
        val parts = normalized.split(':')
        val (h, m, secPart) = if (parts.size == 3) {
            Triple(parts[0].toLong(), parts[1].toLong(), parts[2])
        } else {
            Triple(0L, parts[0].toLong(), parts[1])
        }
        val secPieces = secPart.split('.')
        val s = secPieces[0].toLong()
        val ms = secPieces.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
        return (((h * 60L + m) * 60L) + s) * 1000L + ms
    }

    private fun formatTimestamp(rawMs: Long, sep: Char, forceHours: Boolean): String {
        val clamped = rawMs.coerceAtLeast(0L)
        val totalSec = clamped / 1000L
        val ms = clamped % 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (forceHours || h > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, sep, ms)
        } else {
            String.format(Locale.US, "%02d:%02d%c%03d", m, s, sep, ms)
        }
    }
}

// ---- 5. Transmission RPC v17 JSON Parser ----

object TransmissionJsonParser {
    fun parseTorrents(rawJson: String?): List<RemoteTorrentItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = v9Json.parseToJsonElement(rawJson).jsonObject
            val arr = (root["arguments"] as? JsonObject)?.get("torrents") as? JsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val hash = obj["hashString"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: obj["id"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val size = obj["totalSize"]?.jsonPrimitive?.longOrNull ?: 0L
                val left = obj["leftUntilDone"]?.jsonPrimitive?.longOrNull ?: 0L
                val done = (size - left).coerceAtLeast(0L)
                val progress = obj["percentDone"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0f, 1f)
                    ?: if (size > 0L) (done.toFloat() / size.toFloat()).coerceIn(0f, 1f) else 0f
                val dlSpeed = obj["rateDownload"]?.jsonPrimitive?.longOrNull ?: 0L
                val ulSpeed = obj["rateUpload"]?.jsonPrimitive?.longOrNull ?: 0L
                val rawStatus = obj["status"]?.jsonPrimitive?.intOrNull ?: 0
                val status = when (rawStatus) {
                    0 -> RemoteTorrentStatus.PAUSED
                    1, 2 -> RemoteTorrentStatus.CHECKING
                    3 -> RemoteTorrentStatus.QUEUED
                    4 -> RemoteTorrentStatus.DOWNLOADING
                    5 -> RemoteTorrentStatus.QUEUED
                    6 -> RemoteTorrentStatus.SEEDING
                    else -> if (progress >= 1f) RemoteTorrentStatus.COMPLETED else RemoteTorrentStatus.QUEUED
                }
                val eta = if (dlSpeed > 0L && left > 0L) left / dlSpeed else null
                RemoteTorrentItem(
                    id = hash,
                    name = obj["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { hash } ?: hash,
                    serverType = RemoteServerType.TRANSMISSION,
                    sizeBytes = size,
                    downloadedBytes = done,
                    uploadedBytes = obj["uploadedEver"]?.jsonPrimitive?.longOrNull ?: 0L,
                    progress = progress,
                    downloadSpeedBps = dlSpeed,
                    uploadSpeedBps = ulSpeed,
                    etaSeconds = eta,
                    seeders = obj["peersSendingToUs"]?.jsonPrimitive?.intOrNull ?: 0,
                    leechers = obj["peersGettingFromUs"]?.jsonPrimitive?.intOrNull ?: 0,
                    ratio = obj["uploadRatio"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    status = status,
                    savePath = obj["downloadDir"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        }.getOrDefault(emptyList())
    }
}
