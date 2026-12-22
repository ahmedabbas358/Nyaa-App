package com.aniflow.core.common.anime

import com.aniflow.core.common.util.AnimeTitleCleaner
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Single canonical specification for every official Nyaa.si category and subcategory (0_0 .. 6_2).
 * Shared across :provider:core, :provider:nyaa, :core:ui, :feature:search, and remote torrent tagging.
 */
data class NyaaCategorySpec(
    val code: String,
    val parentCode: String?,
    val labelEn: String,
    val labelAr: String,
    val shortLabelEn: String,
    val shortLabelAr: String,
    val qbitCategory: String,
    val supportsEpisodeGrouping: Boolean = false
) {
    val isParent: Boolean get() = parentCode == null
    val isAnime: Boolean get() = code.startsWith("1_")
}

/**
 * Canonical mapping between official MyAnimeList numeric genre/theme/demographic IDs,
 * AniList genre names, Arabic labels, and default Nyaa.si torrent category codes.
 */
data class UnifiedGenreSpec(
    val malId: Int,
    val malName: String,
    val anilistName: String?,
    val labelAr: String,
    val group: GenreGroup,
    val defaultNyaaCategoryCode: String = "1_2"
) {
    enum class GenreGroup { GENRE, EXPLICIT, THEME, DEMOGRAPHIC }
}

/**
 * Smart multi-candidate Nyaa search plan generated from an Anime catalog entry.
 */
data class AnimeNyaaSearchPlan(
    val primaryQuery: String,
    val alternativeQueries: List<String>,
    val categoryCode: String,
    val suggestedFilterMode: String, // 0=All, 1=NoRemakes, 2=TrustedOnly
    val episodeNumber: Int? = null,
    val preferBatch: Boolean = false
)

/**
 * Precision engineering bridge uniting:
 * - All 23 official Nyaa.si categories & subcategories
 * - Official MyAnimeList genres / themes / demographics (numeric IDs)
 * - AniList genres & formats
 * - Smart Anime -> Nyaa query & category generation
 */
object UnifiedCategoryBridge {

    val ALL_NYAA_CATEGORIES: List<NyaaCategorySpec> = listOf(
        NyaaCategorySpec("0_0", null, "All categories", "كل التصنيفات", "All", "الكل", "Nyaa"),

        // 1_x Anime
        NyaaCategorySpec("1_0", null, "Anime", "أنمي", "Anime", "أنمي", "Anime", supportsEpisodeGrouping = true),
        NyaaCategorySpec("1_2", "1_0", "Anime - English-translated", "أنمي - مترجم إنجليزي", "Eng Sub", "إنجليزي", "Anime", supportsEpisodeGrouping = true),
        NyaaCategorySpec("1_3", "1_0", "Anime - Non-English-translated", "أنمي - ترجمات أخرى", "Non-Eng", "ترجمات أخرى", "Anime", supportsEpisodeGrouping = true),
        NyaaCategorySpec("1_4", "1_0", "Anime - Raw", "أنمي - خام (Raw)", "Raw", "خام", "Anime-Raw", supportsEpisodeGrouping = true),
        NyaaCategorySpec("1_1", "1_0", "Anime - Music Video", "أنمي - فيديو موسيقي (AMV)", "AMV", "AMV", "Anime-AMV", supportsEpisodeGrouping = false),

        // 2_x Audio
        NyaaCategorySpec("2_0", null, "Audio", "صوتيات وموسيقى", "Audio", "صوتيات", "Anime-Audio"),
        NyaaCategorySpec("2_1", "2_0", "Audio - Lossless", "صوتيات - بدون فقدان (FLAC)", "Lossless", "FLAC", "Anime-Audio"),
        NyaaCategorySpec("2_2", "2_0", "Audio - Lossy", "صوتيات - مضغوطة (MP3/AAC)", "Lossy", "MP3/AAC", "Anime-Audio"),

        // 3_x Literature
        NyaaCategorySpec("3_0", null, "Literature", "مانجا وروايات", "Literature", "مانجا/روايات", "Manga"),
        NyaaCategorySpec("3_1", "3_0", "Literature - English-translated", "مانجا/روايات - إنجليزي", "Eng", "إنجليزي", "Manga"),
        NyaaCategorySpec("3_2", "3_0", "Literature - Non-English-translated", "مانجا/روايات - لغات أخرى", "Non-Eng", "لغات أخرى", "Manga"),
        NyaaCategorySpec("3_3", "3_0", "Literature - Raw", "مانجا/روايات - خام", "Raw", "خام", "Manga-Raw"),

        // 4_x Live Action
        NyaaCategorySpec("4_0", null, "Live Action", "تمثيل واقعي (Live Action)", "Live Action", "واقعي", "LiveAction"),
        NyaaCategorySpec("4_1", "4_0", "Live Action - English-translated", "تمثيل واقعي - إنجليزي", "Eng", "إنجليزي", "LiveAction"),
        NyaaCategorySpec("4_2", "4_0", "Live Action - Idol/Promotional Video", "تمثيل واقعي - ترويجي/آيدول", "Idol/PV", "ترويجي", "LiveAction"),
        NyaaCategorySpec("4_3", "4_0", "Live Action - Non-English-translated", "تمثيل واقعي - لغات أخرى", "Non-Eng", "لغات أخرى", "LiveAction"),
        NyaaCategorySpec("4_4", "4_0", "Live Action - Raw", "تمثيل واقعي - خام", "Raw", "خام", "LiveAction"),

        // 5_x Pictures
        NyaaCategorySpec("5_0", null, "Pictures", "صور وكتب فنية", "Pictures", "صور", "Pictures"),
        NyaaCategorySpec("5_1", "5_0", "Pictures - Graphics", "صور - رسومات/آرت بوك", "Graphics", "رسومات", "Pictures"),
        NyaaCategorySpec("5_2", "5_0", "Pictures - Photos", "صور - فوتوغرافية", "Photos", "فوتوغرافيا", "Pictures"),

        // 6_x Software
        NyaaCategorySpec("6_0", null, "Software", "برامج وألعاب", "Software", "برامج/ألعاب", "Software"),
        NyaaCategorySpec("6_1", "6_0", "Software - Applications", "برامج - تطبيقات", "Apps", "تطبيقات", "Software"),
        NyaaCategorySpec("6_2", "6_0", "Software - Games", "برامج - ألعاب", "Games", "ألعاب", "Games")
    )

    val PARENT_NYAA_CATEGORIES: List<NyaaCategorySpec> = ALL_NYAA_CATEGORIES.filter { it.isParent }

    private val categoriesByCode: Map<String, NyaaCategorySpec> =
        ALL_NYAA_CATEGORIES.associateBy { it.code }

    fun findNyaaCategory(code: String?): NyaaCategorySpec =
        categoriesByCode[code?.trim()] ?: categoriesByCode.getValue("0_0")

    fun subcategoriesOf(parentOrChildCode: String?): List<NyaaCategorySpec> {
        val spec = findNyaaCategory(parentOrChildCode)
        val rootCode = spec.parentCode ?: spec.code
        if (rootCode == "0_0") return emptyList()
        val parent = categoriesByCode[rootCode] ?: return emptyList()
        val children = ALL_NYAA_CATEGORIES.filter { it.parentCode == rootCode }
        return listOf(parent) + children
    }

    fun parentCodeOf(code: String?): String {
        val spec = findNyaaCategory(code)
        return spec.parentCode ?: spec.code
    }

    fun qbitCategoryForNyaa(code: String?): String = findNyaaCategory(code).qbitCategory

    /**
     * Complete official MyAnimeList genres/themes/demographics mapped cleanly to AniList & Nyaa.
     */
    val UNIFIED_GENRES: List<UnifiedGenreSpec> = listOf(
        // Core Genres
        UnifiedGenreSpec(1, "Action", "Action", "أكشن", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(2, "Adventure", "Adventure", "مغامرة", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(5, "Avant Garde", "Psychological", "طليعي", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(46, "Award Winning", null, "حائز على جوائز", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(28, "Boys Love", null, "ياوي/شونن آي", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(4, "Comedy", "Comedy", "كوميديا", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(8, "Drama", "Drama", "دراما", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(10, "Fantasy", "Fantasy", "فانتازيا", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(26, "Girls Love", null, "يوري/شوجو آي", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(47, "Gourmet", null, "طعام وطبخ", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(14, "Horror", "Horror", "رعب", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(7, "Mystery", "Mystery", "غموض", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(22, "Romance", "Romance", "رومانسي", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(24, "Sci-Fi", "Sci-Fi", "خيال علمي", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(36, "Slice of Life", "Slice of Life", "شريحة من الحياة", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(30, "Sports", "Sports", "رياضة", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(37, "Supernatural", "Supernatural", "خارق للطبيعة", UnifiedGenreSpec.GenreGroup.GENRE),
        UnifiedGenreSpec(41, "Suspense", "Thriller", "إثارة وتشويق", UnifiedGenreSpec.GenreGroup.GENRE),

        // Explicit
        UnifiedGenreSpec(9, "Ecchi", "Ecchi", "إيتشي", UnifiedGenreSpec.GenreGroup.EXPLICIT),

        // Major Themes (bridged accurately to AniList where applicable)
        UnifiedGenreSpec(62, "Isekai", "Fantasy", "إيسيكاي", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(66, "Mahou Shoujo", "Mahou Shoujo", "فتيات ساحرات", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(18, "Mecha", "Mecha", "ميكا", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(19, "Music", "Music", "موسيقى", UnifiedGenreSpec.GenreGroup.THEME, defaultNyaaCategoryCode = "2_0"),
        UnifiedGenreSpec(40, "Psychological", "Psychological", "نفسي", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(13, "Historical", null, "تاريخي", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(17, "Martial Arts", "Action", "فنون قتالية", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(38, "Military", "Action", "عسكري", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(23, "School", "Slice of Life", "مدرسي", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(29, "Space", "Sci-Fi", "فضاء", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(31, "Super Power", "Action", "قوى خارقة", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(32, "Vampire", "Supernatural", "مصاصو دماء", UnifiedGenreSpec.GenreGroup.THEME),
        UnifiedGenreSpec(11, "Strategy Game", null, "ألعاب استراتيجية", UnifiedGenreSpec.GenreGroup.THEME),

        // Demographics
        UnifiedGenreSpec(27, "Shounen", null, "شونين", UnifiedGenreSpec.GenreGroup.DEMOGRAPHIC),
        UnifiedGenreSpec(42, "Seinen", null, "سينين", UnifiedGenreSpec.GenreGroup.DEMOGRAPHIC),
        UnifiedGenreSpec(25, "Shoujo", null, "شوجو", UnifiedGenreSpec.GenreGroup.DEMOGRAPHIC),
        UnifiedGenreSpec(43, "Josei", null, "جوسي", UnifiedGenreSpec.GenreGroup.DEMOGRAPHIC),
        UnifiedGenreSpec(15, "Kids", null, "أطفال", UnifiedGenreSpec.GenreGroup.DEMOGRAPHIC)
    )

    private val genresByMalId: Map<Int, UnifiedGenreSpec> = UNIFIED_GENRES.associateBy { it.malId }
    private val genresByLowerName: Map<String, UnifiedGenreSpec> = buildMap {
        UNIFIED_GENRES.forEach { spec ->
            put(spec.malName.lowercase(), spec)
            spec.anilistName?.lowercase()?.let { putIfAbsent(it, spec) }
        }
    }

    fun findGenreByMalId(malId: Int): UnifiedGenreSpec? = genresByMalId[malId]

    fun findGenreByName(name: String?): UnifiedGenreSpec? =
        name?.trim()?.lowercase()?.let { genresByLowerName[it] }

    fun toMalGenreId(genreName: String?): Int? = findGenreByName(genreName)?.malId

    fun toAnilistGenreName(malNameOrId: String): String? {
        val id = malNameOrId.toIntOrNull()
        if (id != null) return genresByMalId[id]?.anilistName
        return findGenreByName(malNameOrId)?.anilistName
    }

    fun formatFromMalMediaType(raw: String?): AnimeFormat = when (raw?.trim()?.lowercase()) {
        "tv" -> AnimeFormat.TV
        "tv_special", "special" -> AnimeFormat.SPECIAL
        "movie" -> AnimeFormat.MOVIE
        "ova" -> AnimeFormat.OVA
        "ona" -> AnimeFormat.ONA
        "music", "cm", "pv" -> AnimeFormat.MUSIC
        else -> AnimeFormat.TV
    }

    fun malMediaTypeFromFormat(format: AnimeFormat): String = when (format) {
        AnimeFormat.TV -> "tv"
        AnimeFormat.TV_SHORT -> "tv"
        AnimeFormat.MOVIE -> "movie"
        AnimeFormat.OVA -> "ova"
        AnimeFormat.ONA -> "ona"
        AnimeFormat.SPECIAL -> "special"
        AnimeFormat.MUSIC -> "music"
    }

    fun airingStatusFromMal(raw: String?): AnimeAiringStatus = when (raw?.trim()?.lowercase()) {
        "currently_airing", "airing" -> AnimeAiringStatus.RELEASING
        "finished_airing", "finished", "complete" -> AnimeAiringStatus.FINISHED
        "not_yet_aired", "upcoming" -> AnimeAiringStatus.NOT_YET_RELEASED
        else -> AnimeAiringStatus.FINISHED
    }

    fun defaultNyaaCategoryForAnime(format: AnimeFormat, genres: List<String> = emptyList()): String {
        return when (format) {
            AnimeFormat.MUSIC -> if (genres.any { it.equals("Music", ignoreCase = true) }) "1_1" else "2_0"
            else -> "1_2" // Anime - English-translated
        }
    }

    /**
     * Generates ranked Nyaa.si query candidates and category parameters for an Anime entry.
     * Supports single episodes (zero-padded), complete season batches, movies, and sequel titles.
     */
    fun buildNyaaSearchPlan(
        item: AnimeCatalogItem,
        episodeNumber: Int? = null,
        preferBatch: Boolean = false
    ): AnimeNyaaSearchPlan {
        val rawTitles = buildList {
            if (item.titleRomaji.isNotBlank()) add(item.titleRomaji)
            item.titleEnglish?.takeIf { it.isNotBlank() }?.let { add(it) }
            item.synonyms
                .map { it.trim() }
                .filter { it.length in 3..48 && it.any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' } }
                .take(2)
                .forEach { add(it) }
        }.distinctBy { it.lowercase() }

        val cleanBaseTitles = rawTitles
            .map { title ->
                title
                    .replace(Regex("""[:/\\|]+"""), " ")
                    .replace(Regex("""\s{2,}"""), " ")
                    .trim()
            }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(item.displayTitle) }

        val epSuffix = episodeNumber?.takeIf { it > 0 }?.let { " ${it.toString().padStart(2, '0')}" }.orEmpty()
        val batchSuffix = if (preferBatch && episodeNumber == null) " Batch" else ""
        val yearSuffix = if (item.format == AnimeFormat.MOVIE && item.seasonYear != null) " ${item.seasonYear}" else ""

        val candidates = linkedSetOf<String>()
        cleanBaseTitles.forEach { base ->
            candidates.add("$base$epSuffix$batchSuffix".trim())
            if (yearSuffix.isNotBlank() && episodeNumber == null) {
                candidates.add("$base$yearSuffix".trim())
            }
            val cleaned = AnimeTitleCleaner.extractCleanAnimeQuery(base)
            if (cleaned.length >= 3 && !cleaned.equals(base, ignoreCase = true)) {
                candidates.add("$cleaned$epSuffix$batchSuffix".trim())
            }
        }
        // Always include bare title fallback for batches/movies so users never get zero results
        if (preferBatch || episodeNumber != null) {
            candidates.add(cleanBaseTitles.first())
        }

        val list = candidates.toList()
        return AnimeNyaaSearchPlan(
            primaryQuery = list.first(),
            alternativeQueries = list.drop(1),
            categoryCode = defaultNyaaCategoryForAnime(item.format, item.genres),
            suggestedFilterMode = if (item.format == AnimeFormat.MOVIE || preferBatch) "0" else "0",
            episodeNumber = episodeNumber,
            preferBatch = preferBatch
        )
    }

    fun buildNyaaPortalUrl(
        baseMirror: String,
        query: String,
        categoryCode: String = "1_2",
        filterMode: String = "0",
        sort: String = "seeders",
        order: String = "desc"
    ): String {
        val base = baseMirror.trim().trimEnd('/').ifBlank { "https://nyaa.si" }
        val encQ = if (query.isNotBlank()) "&q=${URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())}" else ""
        return "$base/?f=$filterMode&c=$categoryCode$encQ&s=$sort&o=$order"
    }

    fun buildMalAnimeUrl(malId: Int): String = "https://myanimelist.net/anime/$malId"
    fun buildAnilistAnimeUrl(anilistId: Int): String = "https://anilist.co/anime/$anilistId"
}
