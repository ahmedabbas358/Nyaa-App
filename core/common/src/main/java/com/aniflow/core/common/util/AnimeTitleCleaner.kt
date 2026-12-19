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

    fun extractFirstImageUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val candidates = sequenceOf(
            markdownImageRegex.findAll(text).map { it.groupValues[1] },
            htmlImageRegex.findAll(text).map { it.groupValues[1] },
            directImageUrlRegex.findAll(text).map { it.value }
        ).flatten()

        return candidates
            .map { it.trim() }
            .firstOrNull { url ->
                val lower = url.lowercase()
                (lower.startsWith("https://") || lower.startsWith("http://")) &&
                    !lower.contains("shields.io") &&
                    !lower.contains("favicon") &&
                    !lower.contains("/avatar") &&
                    !lower.endsWith(".svg")
            }
            ?.let { if (it.startsWith("http://")) "https://${it.removePrefix("http://")}" else it }
    }
}
