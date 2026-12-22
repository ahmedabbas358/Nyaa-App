package com.aniflow.core.common.torrent

import com.aniflow.core.common.util.AnimeTitleCleaner
import java.util.Locale

/**
 * Result of parsing a torrent entry or local anime video filename into structured series/episode info.
 */
data class ParsedMediaEpisodeInfo(
    val cleanTitle: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeEndNumber: Int? = null,
    val isBatch: Boolean = false,
    val resolution: String? = null,
    val isVideo: Boolean = false,
    val isSubtitle: Boolean = false
)

/**
 * Pure-Kotlin fansub filename parser & anime episode matcher.
 * Links Nyaa torrents, qBittorrent/Aria2 files, and local MediaStore/SAF videos cleanly
 * to MyAnimeList/AniList anime entries and episode numbers — plus finds sidecar subtitles.
 */
object TorrentFileEpisodeMatcher {

    private val VIDEO_EXTS = setOf("mkv", "mp4", "webm", "avi", "mov", "m4v", "ts")
    private val SUBTITLE_EXTS = setOf("srt", "vtt", "ass", "ssa")

    private val SXXEXX_REGEX = Regex("""(?i)\bS(\d{1,2})\s*E(\d{1,4})(?:\s*[-~]\s*E?(\d{1,4}))?\b""")
    private val EP_KEYWORD_REGEX = Regex("""(?i)\b(?:EP|Episode|E)\s*#?\s*(\d{1,4})(?:\s*[-~]\s*(\d{1,4}))?\b""")
    private val DASH_EP_REGEX = Regex("""\s[-–—]\s(\d{1,4})(?:\.\d+)?(?:\s*v\d+)?(?:\s*[-~]\s*(\d{1,4}))?(?=\s|\(|\[|$|\.)""")
    private val BRACKET_EP_REGEX = Regex("""\[(\d{2,3})(?:v\d)?]""")
    private val BATCH_RANGE_REGEX = Regex("""(?i)(?:\bbatch\b|\bcomplete\b|\b(\d{1,3})\s*[-~]\s*(\d{1,3})\b)""")
    private val SEASON_REGEX = Regex("""(?i)\b(?:S(\d{1,2})|Season\s+(\d{1,2})|(\d{1,2})(?:st|nd|rd|th)\s+Season)\b""")
    private val RESOLUTION_REGEX = Regex("""(?i)\b(2160p|4K|1080p|720p|480p|540p)\b""")
    private val CRC_REGEX = Regex("""\[[0-9A-Fa-f]{8}]""")
    private val YEAR_REGEX = Regex("""\b(19[7-9]\d|20[0-3]\d)\b""")
    private val STOP_WORDS = setOf(
        "the", "and", "of", "no", "to", "in", "a", "an", "for", "with", "tv", "season", "part", "cour"
    )

    fun parseFilename(rawPathOrName: String): ParsedMediaEpisodeInfo {
        val fileName = rawPathOrName.substringAfterLast('/').substringAfterLast('\\').trim()
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val isVideo = ext in VIDEO_EXTS
        val isSubtitle = ext in SUBTITLE_EXTS
        val withoutExt = if (isVideo || isSubtitle) fileName.substringBeforeLast('.') else fileName
        val sanitized = withoutExt
            .replace(CRC_REGEX, " ")
            .replace('_', ' ')

        val resolution = RESOLUTION_REGEX.find(sanitized)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)
            ?.replace("P", "p")

        var seasonNum: Int? = null
        var epStart: Int? = null
        var epEnd: Int? = null

        SXXEXX_REGEX.find(sanitized)?.let { m ->
            seasonNum = m.groupValues[1].toIntOrNull()
            epStart = m.groupValues[2].toIntOrNull()
            epEnd = m.groupValues.getOrNull(3)?.toIntOrNull()
        }

        if (seasonNum == null) {
            SEASON_REGEX.find(sanitized)?.let { m ->
                seasonNum = (m.groupValues[1].ifBlank {
                    m.groupValues[2].ifBlank { m.groupValues[3] }
                }).toIntOrNull()
            }
        }

        if (epStart == null) {
            // Strip resolution/codec/year tokens before numeric episode detection to avoid false hits
            val safeForEp = sanitized
                .replace(RESOLUTION_REGEX, " ")
                .replace(Regex("""(?i)\b(?:x264|x265|h\.?264|h\.?265|hevc|av1|10bit|8bit|5\.1|2\.0|7\.1)\b"""), " ")
                .replace(YEAR_REGEX, " ")

            DASH_EP_REGEX.find(safeForEp)?.let { m ->
                epStart = m.groupValues[1].toIntOrNull()
                epEnd = m.groupValues.getOrNull(2)?.toIntOrNull()
            } ?: EP_KEYWORD_REGEX.find(safeForEp)?.let { m ->
                epStart = m.groupValues[1].toIntOrNull()
                epEnd = m.groupValues.getOrNull(2)?.toIntOrNull()
            } ?: BRACKET_EP_REGEX.find(safeForEp)?.let { m ->
                val num = m.groupValues[1].toIntOrNull()
                if (num != null && num in 1..2500) epStart = num
            }
        }

        val isBatch = (epEnd != null && epStart != null && epEnd!! > epStart!!) ||
            BATCH_RANGE_REGEX.containsMatchIn(sanitized)

        // Guard against impossible episode numbers like 1080/2160
        if (epStart in setOf(480, 540, 720, 1080, 2160)) epStart = null

        val cleanTitle = AnimeTitleCleaner.extractCleanAnimeQuery(fileName)
        return ParsedMediaEpisodeInfo(
            cleanTitle = cleanTitle,
            seasonNumber = seasonNum,
            episodeNumber = if (isBatch && epEnd != null) null else epStart,
            episodeEndNumber = epEnd,
            isBatch = isBatch,
            resolution = resolution,
            isVideo = isVideo,
            isSubtitle = isSubtitle
        )
    }

    /**
     * Scores how well a parsed filename matches an anime's known titles (English, Romaji, synonyms).
     * Returns 0.0..1.0; >= 0.55 is considered a reliable match.
     */
    fun matchTitleScore(parsedTitle: String, candidateTitles: List<String>): Double {
        val fileTokens = tokenize(parsedTitle)
        if (fileTokens.isEmpty()) return 0.0

        var best = 0.0
        for (raw in candidateTitles) {
            val candTokens = tokenize(raw)
            if (candTokens.isEmpty()) continue
            val intersection = fileTokens.intersect(candTokens).size
            if (intersection == 0) continue

            val union = fileTokens.union(candTokens).size
            val jaccard = intersection.toDouble() / union.toDouble()
            val recall = intersection.toDouble() / candTokens.size.toDouble()
            val precision = intersection.toDouble() / fileTokens.size.toDouble()
            val score = (0.45 * jaccard) + (0.35 * recall) + (0.20 * precision)
            if (score > best) best = score
        }
        return best
    }

    fun matchesAnimeAndEpisode(
        fileName: String,
        candidateTitles: List<String>,
        targetEpisode: Int? = null
    ): Boolean {
        val parsed = parseFilename(fileName)
        if (targetEpisode != null && parsed.episodeNumber != targetEpisode) return false
        return matchTitleScore(parsed.cleanTitle, candidateTitles) >= 0.55
    }

    /**
     * Finds the best sidecar subtitle path for a given video file path from a list of sibling paths.
     */
    fun findMatchingSubtitlePath(videoPath: String, siblingPaths: List<String>): String? {
        val videoBase = videoPath.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
        val videoDir = videoPath.substringBeforeLast('/', "")
        val videoEp = parseFilename(videoPath).episodeNumber

        val candidates = siblingPaths.filter { path ->
            val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
            ext in SUBTITLE_EXTS && path.substringBeforeLast('/', "") == videoDir
        }
        // Exact stem match first (e.g. show_01.mkv <-> show_01.srt or show_01.ar.srt)
        candidates.firstOrNull { sub ->
            val subBase = sub.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            subBase.equals(videoBase, ignoreCase = true) ||
                subBase.startsWith("$videoBase.", ignoreCase = true)
        }?.let { return it }

        // Otherwise episode number match inside the same directory
        if (videoEp != null) {
            return candidates.firstOrNull { parseFilename(it).episodeNumber == videoEp }
        }
        return null
    }

    private fun tokenize(raw: String): Set<String> = raw
        .lowercase(Locale.ROOT)
        .replace(Regex("""[^a-z0-9\u0600-\u06FF\u3040-\u30FF\u4E00-\u9FFF]+"""), " ")
        .split(' ')
        .map { it.trim() }
        .filter { it.length >= 2 && it !in STOP_WORDS }
        .toSet()
}
