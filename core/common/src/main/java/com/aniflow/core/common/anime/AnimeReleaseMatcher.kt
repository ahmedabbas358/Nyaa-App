package com.aniflow.core.common.anime

import com.aniflow.core.common.platform.IndexerReleaseSummary
import com.aniflow.core.common.torrent.TorrentFileEpisodeMatcher
import com.aniflow.core.common.util.AnimeTitleCleaner
import java.util.Locale

/**
 * Internal unified anime identity binding MAL, AniList, titles, seasons, and aliases.
 * Never assumes Nyaa results embed a MAL ID directly.
 */
data class UnifiedAnimeIdentity(
    val internalId: String,
    val malId: Int? = null,
    val anilistId: Int? = null,
    val mainTitle: String,
    val englishTitle: String? = null,
    val japaneseTitle: String? = null,
    val alternativeTitles: List<String> = emptyList(),
    val seasonNumber: Int? = null,
    val seasonYear: Int? = null,
    val format: AnimeFormat = AnimeFormat.TV,
    val totalEpisodes: Int? = null,
    val relatedInternalIds: List<String> = emptyList(),
    val nyaaSearchAliases: List<String> = emptyList()
) {
    val allCandidateTitles: List<String>
        get() = buildList {
            if (mainTitle.isNotBlank()) add(mainTitle)
            englishTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
            japaneseTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(alternativeTitles.filter { it.isNotBlank() })
            addAll(nyaaSearchAliases.filter { it.isNotBlank() })
        }.distinctBy { it.lowercase(Locale.ROOT) }
}

/**
 * Explicit confidence levels for automatic MAL ↔ Nyaa ↔ Local matching.
 * Low-confidence matches (`POSSIBLE_MATCH`, `UNVERIFIED_MATCH`) must NOT auto-link without review.
 */
enum class MatchConfidence(val rank: Int, val labelEn: String, val labelAr: String) {
    EXACT_MATCH(4, "Exact Match", "تطابق تام"),
    HIGH_CONFIDENCE(3, "High Confidence", "ثقة عالية"),
    POSSIBLE_MATCH(2, "Possible Match", "تطابق محتمل"),
    UNVERIFIED_MATCH(1, "Unverified", "غير مؤكد");

    val canAutoLink: Boolean get() = this == EXACT_MATCH || this == HIGH_CONFIDENCE

    companion object {
        fun fromName(raw: String?): MatchConfidence =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: UNVERIFIED_MATCH
    }
}

/**
 * Structured metadata extracted from a fansub/torrent release title.
 * Any absent field stays null rather than being guessed as confirmed.
 */
data class StructuredReleaseMetadata(
    val rawTitle: String,
    val releaseGroup: String? = null,
    val cleanAnimeTitle: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeEndNumber: Int? = null,
    val year: Int? = null,
    val resolution: String? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val bitDepth: String? = null,
    val sourceType: String? = null,
    val subtitleLanguages: Set<String> = emptySet(),
    val isDualAudio: Boolean = false,
    val isBatch: Boolean = false,
    val version: Int? = null,
    val fileExtension: String? = null
)

/**
 * Configurable weights for Release Quality Scoring.
 * Ensures seeders or huge file sizes alone do NOT outrank accurate matching & clean encoding.
 */
data class ReleaseQualityWeights(
    val titleMatchWeight: Int = 40,
    val seasonEpisodeWeight: Int = 20,
    val preferredResolution: String = "1080p",
    val resolutionWeight: Int = 14,
    val sourceWeight: Int = 10,
    val codecWeight: Int = 8,
    val preferredSubtitleLang: String? = "en",
    val subtitleMatchWeight: Int = 10,
    val preferDualAudio: Boolean = false,
    val dualAudioBonus: Int = 6,
    val trustedBonus: Int = 12,
    val remakePenalty: Int = -18,
    val maxSeederBonus: Int = 10,
    val idealSingleEpRangeBytes: LongRange = 220L * 1024 * 1024..2_200L * 1024 * 1024
)

data class EpisodeMappingRule(
    val internalAnimeId: String,
    val seasonNumber: Int,
    val courNumber: Int? = null,
    val externalEpisodeStart: Int = 1,
    val malEpisodeOffset: Int = 0, // e.g. Cour 2 starts file EP 01 -> MAL EP 13 (offset = 12)
    val mediaKind: String = "TV", // TV, MOVIE, OVA, ONA, SPECIAL, RECAP, BATCH
    val isManualOverride: Boolean = false
)

data class MatchedReleaseResult(
    val release: IndexerReleaseSummary,
    val metadata: StructuredReleaseMetadata,
    val titleSimilarity: Double,
    val confidence: MatchConfidence,
    val qualityScore: Int,
    val mappedMalEpisode: Int?,
    val scoreBreakdown: List<String>
) {
    val requiresManualReview: Boolean get() = !confidence.canAutoLink
}

/**
 * Advanced structured anime release title parser covering fansub/web/BD conventions.
 */
object ReleaseTitleParser {
    private val GROUP_REGEX = Regex("""^\s*\[([^\[\]]{1,36})]""")
    private val RES_REGEX = Regex("""(?i)\b(2160p|4K|1080p|720p|480p)\b""")
    private val VIDEO_CODEC_REGEX = Regex("""(?i)\b(AV1|HEVC|H\.?265|x265|H\.?264|x264)\b""")
    private val AUDIO_CODEC_REGEX = Regex("""(?i)\b(FLAC|Opus|AAC|E-?AC-?3|AC-?3|DTS(?:-HD)?)\b""")
    private val BIT_DEPTH_REGEX = Regex("""(?i)\b(10[\s-]?bit|8[\s-]?bit|Hi10P?)\b""")
    private val SOURCE_REGEX = Regex("""(?i)\b(Blu-?Ray|BDRip|BD|WEB-?DL|WEBRip|HDTV|DVDRip)\b""")
    private val DUAL_AUDIO_REGEX = Regex("""(?i)\b(dual[\s._-]?audio|multi[\s._-]?audio|jpn\+eng|eng\+jpn)\b""")
    private val VERSION_REGEX = Regex("""(?i)(?:\b\d{1,4}|\])\s*v([2-9])\b|\bv([2-9])\b(?=\s|\(|\[|$|\.)""")
    private val YEAR_REGEX = Regex("""\b(19[7-9]\d|20[0-3]\d)\b""")
    private val EXT_REGEX = Regex("""\.([a-zA-Z0-9]{2,4})$""")
    private val KNOWN_EXTS = setOf("mkv", "mp4", "m4v", "webm", "avi", "ts", "srt", "ass", "ssa", "vtt")
    private val RANGE_REGEX = Regex("""(?i)(?:\b(?:S\d{1,2})?\s*E?(\d{1,3})\s*[-~]\s*E?(\d{1,3})\b)""")

    fun parse(rawTitle: String): StructuredReleaseMetadata {
        val trimmed = rawTitle.trim()
        val ext = EXT_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)?.takeIf { it in KNOWN_EXTS }
        val baseParsed = TorrentFileEpisodeMatcher.parseFilename(trimmed)

        val group = GROUP_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim()?.takeIf {
            val l = it.lowercase(Locale.ROOT)
            !RES_REGEX.matches(l) && !VIDEO_CODEC_REGEX.matches(l) && !SOURCE_REGEX.matches(l)
        }

        val resolution = RES_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { r ->
            if (r.equals("4k", ignoreCase = true)) "2160p" else r.lowercase(Locale.ROOT)
        }
        val videoCodec = VIDEO_CODEC_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)?.let {
            when {
                it.contains("265") || it == "HEVC" -> if (it == "HEVC") "HEVC" else "x265"
                it.contains("264") -> "x264"
                else -> it
            }
        }
        val audioCodec = AUDIO_CODEC_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
            when {
                it.equals("flac", true) -> "FLAC"
                it.equals("opus", true) -> "Opus"
                it.equals("aac", true) -> "AAC"
                else -> it.uppercase(Locale.ROOT)
            }
        }
        val bitDepth = BIT_DEPTH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
            if (it.contains("10")) "10-bit" else "8-bit"
        }
        val sourceType = SOURCE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { s ->
            val l = s.lowercase(Locale.ROOT)
            when {
                l.startsWith("blu") || l.startsWith("bd") -> "BluRay"
                l.contains("web-dl") || l.contains("webdl") -> "WEB-DL"
                l.contains("webrip") -> "WEBRip"
                l.contains("hdtv") -> "HDTV"
                else -> s
            }
        }
        val year = YEAR_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val isDualAudio = DUAL_AUDIO_REGEX.containsMatchIn(trimmed)
        val version = VERSION_REGEX.find(trimmed)?.let { m ->
            (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()
        }

        val subs = linkedSetOf<String>()
        if (Regex("""(?i)\b(arabic|ara|ar[\s._-]?sub|مترجم\s*عربي)\b""").containsMatchIn(trimmed)) subs.add("ar")
        if (Regex("""(?i)\b(eng(?:lish)?[\s._-]?sub|msub|esub|english[\s._-]?translated)\b""").containsMatchIn(trimmed)) subs.add("en")
        if (Regex("""(?i)\b(multi[\s._-]?sub|multisub)\b""").containsMatchIn(trimmed)) {
            subs.add("en")
            subs.add("multi")
        }

        var epEnd = baseParsed.episodeEndNumber
        if (epEnd == null && baseParsed.isBatch) {
            RANGE_REGEX.find(trimmed)?.let { m ->
                val a = m.groupValues[1].toIntOrNull()
                val b = m.groupValues[2].toIntOrNull()
                if (a != null && b != null && b > a && b <= 2000 && a !in setOf(264, 265, 480, 720, 1080)) {
                    epEnd = b
                }
            }
        }

        val cleanTitle = AnimeTitleCleaner.extractCleanAnimeQuery(trimmed)
        return StructuredReleaseMetadata(
            rawTitle = trimmed,
            releaseGroup = group,
            cleanAnimeTitle = cleanTitle,
            seasonNumber = baseParsed.seasonNumber,
            episodeNumber = baseParsed.episodeNumber,
            episodeEndNumber = epEnd,
            year = year,
            resolution = resolution,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            bitDepth = bitDepth,
            sourceType = sourceType,
            subtitleLanguages = subs,
            isDualAudio = isDualAudio,
            isBatch = baseParsed.isBatch,
            version = version,
            fileExtension = ext
        )
    }
}

/**
 * Pure-Kotlin Season & Episode Mapping Engine handling multi-season series, split cours,
 * episode offsets, movies, OVAs, ONAs, specials, recaps, and manual user overrides.
 */
object SeasonEpisodeMapper {
    fun resolveMalEpisode(
        detectedEpisode: Int?,
        detectedSeason: Int?,
        rules: List<EpisodeMappingRule>
    ): Int? {
        if (detectedEpisode == null || detectedEpisode <= 0) return null
        val manual = rules.firstOrNull {
            it.isManualOverride && (detectedSeason == null || it.seasonNumber == detectedSeason)
        }
        val rule = manual ?: rules.firstOrNull {
            detectedSeason != null && it.seasonNumber == detectedSeason
        } ?: rules.firstOrNull()
        return if (rule != null) {
            (detectedEpisode + rule.malEpisodeOffset).coerceAtLeast(1)
        } else {
            detectedEpisode
        }
    }

    fun isRecapTitle(title: String): Boolean =
        Regex("""(?i)\b(recap|summary|omnibus|digestion)\b""").containsMatchIn(title)
}

/**
 * Intelligent Anime-to-Release matching & configurable quality scoring engine.
 */
object AnimeReleaseMatcher {

    fun matchRelease(
        identity: UnifiedAnimeIdentity,
        release: IndexerReleaseSummary,
        targetEpisode: Int? = null,
        mappingRules: List<EpisodeMappingRule> = emptyList(),
        weights: ReleaseQualityWeights = ReleaseQualityWeights()
    ): MatchedReleaseResult {
        val meta = ReleaseTitleParser.parse(release.title)
        val similarity = TorrentFileEpisodeMatcher.matchTitleScore(meta.cleanAnimeTitle, identity.allCandidateTitles)
        val seasonMatch = when {
            identity.seasonNumber == null || meta.seasonNumber == null -> true
            identity.seasonNumber == meta.seasonNumber -> true
            else -> false
        }
        val yearMatch = when {
            identity.seasonYear == null || meta.year == null -> true
            kotlin.math.abs(identity.seasonYear - meta.year) <= 1 -> true
            else -> false
        }
        val mappedEp = SeasonEpisodeMapper.resolveMalEpisode(meta.episodeNumber, meta.seasonNumber, mappingRules)
        val epMatches = when {
            targetEpisode == null -> true
            mappedEp == targetEpisode -> true
            meta.isBatch && meta.episodeEndNumber != null && targetEpisode <= meta.episodeEndNumber -> true
            else -> false
        }

        val confidence = when {
            similarity >= 0.85 && seasonMatch && yearMatch && epMatches && !release.isRemake -> MatchConfidence.EXACT_MATCH
            similarity >= 0.65 && seasonMatch && yearMatch && epMatches -> MatchConfidence.HIGH_CONFIDENCE
            similarity >= 0.45 && seasonMatch -> MatchConfidence.POSSIBLE_MATCH
            else -> MatchConfidence.UNVERIFIED_MATCH
        }

        val breakdown = mutableListOf<String>()
        var score = 0

        val titlePts = (similarity * weights.titleMatchWeight).toInt()
        score += titlePts
        breakdown += "Title +$titlePts"

        if (epMatches && seasonMatch) {
            score += weights.seasonEpisodeWeight
            breakdown += "Season/Ep +${weights.seasonEpisodeWeight}"
        } else if (!seasonMatch) {
            score -= weights.seasonEpisodeWeight
            breakdown += "Season mismatch -${weights.seasonEpisodeWeight}"
        }

        if (meta.resolution != null) {
            val resPts = when {
                meta.resolution.equals(weights.preferredResolution, true) -> weights.resolutionWeight
                meta.resolution == "1080p" -> (weights.resolutionWeight * 0.85).toInt()
                meta.resolution == "720p" -> (weights.resolutionWeight * 0.55).toInt()
                meta.resolution == "2160p" -> (weights.resolutionWeight * 0.90).toInt()
                else -> (weights.resolutionWeight * 0.25).toInt()
            }
            score += resPts
            breakdown += "${meta.resolution} +$resPts"
        }

        when (meta.sourceType) {
            "BluRay" -> { score += weights.sourceWeight; breakdown += "BluRay +${weights.sourceWeight}" }
            "WEB-DL" -> { val p = (weights.sourceWeight * 0.8).toInt(); score += p; breakdown += "WEB-DL +$p" }
            "WEBRip" -> { val p = (weights.sourceWeight * 0.5).toInt(); score += p; breakdown += "WEBRip +$p" }
            "HDTV" -> { val p = (weights.sourceWeight * 0.3).toInt(); score += p; breakdown += "HDTV +$p" }
        }

        when (meta.videoCodec) {
            "AV1", "HEVC", "x265" -> { score += weights.codecWeight; breakdown += "${meta.videoCodec} +${weights.codecWeight}" }
            "x264" -> { val p = (weights.codecWeight * 0.6).toInt(); score += p; breakdown += "x264 +$p" }
        }

        if (!meta.isBatch && release.sizeBytes != null && release.sizeBytes > 0L) {
            if (release.sizeBytes in weights.idealSingleEpRangeBytes) {
                score += 4
                breakdown += "Balanced size +4"
            }
        }

        if (weights.preferredSubtitleLang != null &&
            (meta.subtitleLanguages.contains(weights.preferredSubtitleLang) ||
                (weights.preferredSubtitleLang == "en" && release.categoryCode == "1_2"))
        ) {
            score += weights.subtitleMatchWeight
            breakdown += "Sub(${weights.preferredSubtitleLang}) +${weights.subtitleMatchWeight}"
        }

        if (weights.preferDualAudio && meta.isDualAudio) {
            score += weights.dualAudioBonus
            breakdown += "DualAudio +${weights.dualAudioBonus}"
        }

        if (release.isTrusted) {
            score += weights.trustedBonus
            breakdown += "Trusted +${weights.trustedBonus}"
        }
        if (release.isRemake) {
            score += weights.remakePenalty
            breakdown += "Remake ${weights.remakePenalty}"
        }

        // Logarithmic capped seeder bonus so seeders never overpower match accuracy or quality
        if (release.seeders > 0) {
            val seederBonus = kotlin.math.min(
                weights.maxSeederBonus,
                (kotlin.math.ln((release.seeders + 1).toDouble()) * 2.2).toInt()
            )
            score += seederBonus
            if (seederBonus > 0) breakdown += "Seeders +$seederBonus"
        }

        return MatchedReleaseResult(
            release = release,
            metadata = meta,
            titleSimilarity = similarity,
            confidence = confidence,
            qualityScore = score.coerceIn(0, 150),
            mappedMalEpisode = mappedEp,
            scoreBreakdown = breakdown
        )
    }

    fun matchAndRankReleases(
        identity: UnifiedAnimeIdentity,
        releases: List<IndexerReleaseSummary>,
        targetEpisode: Int? = null,
        minConfidence: MatchConfidence = MatchConfidence.POSSIBLE_MATCH,
        hideRemakes: Boolean = false,
        mappingRules: List<EpisodeMappingRule> = emptyList(),
        weights: ReleaseQualityWeights = ReleaseQualityWeights()
    ): List<MatchedReleaseResult> {
        // Deduplicate by infoHash when present so identical torrents from overlapping queries appear once
        val deduped = releases.distinctBy { r ->
            r.infoHash?.takeIf { it.isNotBlank() }?.lowercase(Locale.ROOT) ?: r.releaseId
        }
        return deduped
            .filter { !(hideRemakes && it.isRemake) }
            .map { matchRelease(identity, it, targetEpisode, mappingRules, weights) }
            .filter { it.confidence.rank >= minConfidence.rank }
            .sortedWith(
                compareByDescending<MatchedReleaseResult> { it.confidence.rank }
                    .thenByDescending { it.qualityScore }
                    .thenByDescending { it.release.seeders }
            )
    }
}
