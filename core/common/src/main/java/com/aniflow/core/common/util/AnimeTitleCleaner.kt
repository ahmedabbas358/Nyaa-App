package com.aniflow.core.common.util

/**
 * Pure Kotlin parser that normalizes noisy Nyaa release filenames into clean anime titles
 * suitable for MyAnimeList (Jikan API) lookup, and extracts MAL IDs or embedded preview images.
 */
object AnimeTitleCleaner {

    private val fileExtensionRegex = Regex("""(?i)\.(?:mkv|mp4|avi|webm|flac|ass|srt|mka)$""")
    private val leadingGroupRegex = Regex("""^\s*\[[^\]]+]\s*""")
    private val bracketedTagRegex = Regex("""\[[^\]]*]""")
    private val parenTagRegex = Regex("""\([^)]*\)""")
    private val seasonMarkerRegex = Regex("""(?i)\b(?:S\d{1,2}(?:E\d{1,4})?|\d{1,2}(?:st|nd|rd|th)\s+Season|Season\s+\d+|Part\s+\d+|Cour\s+\d+)\b""")
    private val episodeSuffixRegex = Regex("""(?i)(?:\s+[-–~]\s+|\s+(?:EP?|Episode)\s*#?)\d{1,4}(?:\.\d+)?(?:\s*[-~]\s*\d{1,4})?(?:\s*v\d+)?(?:\s*\bEND\b)?\b.*$""")
    private val episodeRangeRegex = Regex("""\b\d{2,3}\s*[-~]\s*\d{2,3}\b.*$""")
    private val techTokensRegex = Regex(
        """(?i)\b(?:2160p|1080p|720p|480p|540p|4K|UHD|HEVC|x265|x264|H\.?265|H\.?264|AVC|AV1|10[- ]?bit|8[- ]?bit|Hi10P?|WEB-?DL|WEBRip|Blu-?Ray|BDRip|BD|DVDRip|Remux|Dual[- ]?Audio|Multi[- ]?Sub(?:s|title)?|Multi[- ]?Audio|Eng[- ]?Sub(?:bed)?|Subbed|Dubbed|Uncensored|Batch|Complete(?:\s+Series)?|CR|NF|AMZN|HIDIVE|B-?Global|DSNP|ADN|AAC|FLAC|EAC3|AC3|DTS|TrueHD|REPACK|PROPER|EMBER|Judas|v\d+)\b"""
    )
    private val versionTagRegex = Regex("""(?i)\bv\d+\b""")
    private val trailingPunctRegex = Regex("""^[\s\-~:|•/]+|[\s\-~:|•/]+$""")
    private val multiSpaceRegex = Regex("""\s{2,}""")

    private val malUrlRegex = Regex("""(?i)https?://(?:www\.)?myanimelist\.net/anime/(\d+)""")
    private val anilistUrlRegex = Regex("""(?i)https?://(?:www\.)?anilist\.co/anime/(\d+)""")
    private val markdownImageRegex = Regex("""!\[[^]]*]\((https?://[^\s)]+)\)""", RegexOption.IGNORE_CASE)
    private val htmlImageRegex = Regex("""<img[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val directImageUrlRegex = Regex("""https?://[^\s"'<>)]+\.(?:jpg|jpeg|png|webp)(?:\?[^\s"'<>)]*)?""", RegexOption.IGNORE_CASE)

    fun extractCleanAnimeQuery(rawTitle: String): String {
        if (rawTitle.isBlank()) return ""
        var cleaned = rawTitle.trim().replace(fileExtensionRegex, "")
        cleaned = cleaned.replace(leadingGroupRegex, " ")
        cleaned = cleaned.replace('_', ' ')
        // Replace dot separators when dots behave like spaces (e.g. "Anime.Name.1080p.WEB")
        if (!cleaned.contains(' ') && cleaned.count { it == '.' } >= 2) {
            cleaned = cleaned.replace('.', ' ')
        }
        cleaned = cleaned.replace(bracketedTagRegex, " ")
        cleaned = cleaned.replace(parenTagRegex, " ")
        cleaned = cleaned.replace(seasonMarkerRegex, " ")
        cleaned = cleaned.replace(episodeSuffixRegex, " ")
        cleaned = cleaned.replace(episodeRangeRegex, " ")
        cleaned = cleaned.replace(techTokensRegex, " ")
        cleaned = cleaned.replace(versionTagRegex, " ")
        cleaned = cleaned.replace(multiSpaceRegex, " ").trim()
        cleaned = cleaned.replace(trailingPunctRegex, "").trim()

        if (cleaned.length < 2) {
            cleaned = rawTitle
                .trim()
                .replace(fileExtensionRegex, "")
                .replace(leadingGroupRegex, " ")
                .replace(bracketedTagRegex, " ")
                .replace(parenTagRegex, " ")
                .replace('_', ' ')
                .replace(multiSpaceRegex, " ")
                .trim()
        }
        return cleaned.take(64).trim()
    }

    fun extractMalId(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        return malUrlRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun extractAnilistId(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        return anilistUrlRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private val seasonNumberExtractRegex = Regex("""(?i)\b(?:S(\d{1,2})(?:E\d{1,4})?|Season\s+(\d{1,2})|(\d{1,2})(?:st|nd|rd|th)\s+Season)\b""")

    fun extractSeasonAwareQuery(rawTitle: String): String {
        val base = extractCleanAnimeQuery(rawTitle)
        if (base.isBlank()) return ""
        val match = seasonNumberExtractRegex.find(rawTitle) ?: return base
        val seasonNum = (match.groupValues[1].ifBlank {
            match.groupValues[2].ifBlank { match.groupValues[3] }
        }).toIntOrNull()
        return if (seasonNum != null && seasonNum >= 2) {
            "$base Season $seasonNum"
        } else {
            base
        }
    }

    fun extractAllImageUrls(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val seen = linkedSetOf<String>()
        val candidates = sequenceOf(
            markdownImageRegex.findAll(text).map { it.groupValues[1] },
            htmlImageRegex.findAll(text).map { it.groupValues[1] },
            directImageUrlRegex.findAll(text).map { it.value }
        ).flatten()

        for (raw in candidates) {
            val url = raw.trim()
            val lower = url.lowercase()
            if (
                (lower.startsWith("https://") || lower.startsWith("http://")) &&
                !lower.contains("shields.io") &&
                !lower.contains("favicon") &&
                !lower.contains("/avatar") &&
                !lower.endsWith(".svg") &&
                !lower.contains("badge")
            ) {
                val upgraded = if (url.startsWith("http://", ignoreCase = true)) {
                    "https://${url.removePrefix("http://").removePrefix("HTTP://")}"
                } else url
                seen.add(upgraded)
            }
        }
        return seen.toList()
    }

    fun extractFirstImageUrl(text: String?): String? {
        return extractAllImageUrls(text).firstOrNull()
    }
}
