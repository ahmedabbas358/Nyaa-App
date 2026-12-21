package com.aniflow.core.common.anime

/**
 * Lightweight user preference projection passed into [AnimeRecommendationEngine].
 */
data class TrackedAnimeSignal(
    val anilistId: Int,
    val status: AnimeListStatus,
    val personalScore: Int? = null, // 1..10
    val isFavorite: Boolean = false,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val format: AnimeFormat = AnimeFormat.TV
)

data class ScoredAnimeRecommendation(
    val item: AnimeCatalogItem,
    val score: Double,
    val reasonLabel: String
)

/**
 * Pure-Kotlin content-based recommendation engine (Section 10):
 * - Builds positive affinity vectors from Completed/Watching/Rewatching/Favorites/high-rated items
 * - Penalizes genres associated with Dropped titles (gentle dampening, never blind censorship)
 * - Ranks candidates using genre affinity, studio affinity, format fit, community score & popularity
 * - Generates "Recommended for You", "Because You Watched", "Similar Anime", "Hidden Gems", and Random picks
 */
object AnimeRecommendationEngine {

    data class TasteProfile(
        val genreWeights: Map<String, Double>,
        val studioWeights: Map<String, Double>,
        val formatWeights: Map<AnimeFormat, Double>,
        val excludedIds: Set<Int>
    )

    fun buildTasteProfile(signals: List<TrackedAnimeSignal>): TasteProfile {
        val genreWeights = mutableMapOf<String, Double>()
        val studioWeights = mutableMapOf<String, Double>()
        val formatWeights = mutableMapOf<AnimeFormat, Double>()
        val excludedIds = mutableSetOf<Int>()

        for (sig in signals) {
            excludedIds += sig.anilistId
            val baseWeight = when (sig.status) {
                AnimeListStatus.REWATCHING -> 2.4
                AnimeListStatus.COMPLETED -> 1.8
                AnimeListStatus.WATCHING -> 1.6
                AnimeListStatus.PLAN_TO_WATCH -> 0.5
                AnimeListStatus.ON_HOLD -> 0.3
                AnimeListStatus.DROPPED -> -1.4
            }
            val scoreMultiplier = sig.personalScore?.let { s ->
                when {
                    s >= 9 -> 1.8
                    s >= 7 -> 1.25
                    s <= 4 -> -0.8
                    else -> 0.6
                }
            } ?: 1.0
            val favBonus = if (sig.isFavorite) 1.5 else 0.0
            val effective = (baseWeight * scoreMultiplier) + favBonus

            sig.genres.forEach { g ->
                val key = g.trim().lowercase()
                if (key.isNotEmpty()) {
                    genreWeights[key] = (genreWeights[key] ?: 0.0) + effective
                }
            }
            sig.studios.forEach { st ->
                val key = st.trim().lowercase()
                if (key.isNotEmpty()) {
                    studioWeights[key] = (studioWeights[key] ?: 0.0) + (effective * 0.7)
                }
            }
            if (effective > 0) {
                formatWeights[sig.format] = (formatWeights[sig.format] ?: 0.0) + effective * 0.35
            }
        }
        return TasteProfile(genreWeights, studioWeights, formatWeights, excludedIds)
    }

    fun rankRecommendedForYou(
        signals: List<TrackedAnimeSignal>,
        candidates: List<AnimeCatalogItem>,
        limit: Int = 20
    ): List<ScoredAnimeRecommendation> {
        if (candidates.isEmpty()) return emptyList()
        val profile = buildTasteProfile(signals)
        val hasPersonalHistory = profile.genreWeights.isNotEmpty() || profile.studioWeights.isNotEmpty()

        return candidates
            .distinctBy { it.anilistId }
            .filter { it.anilistId !in profile.excludedIds }
            .map { candidate ->
                val qualityPrior = (candidate.averageScore ?: 65) / 100.0 * 3.0
                val popPrior = kotlin.math.ln((candidate.popularity.coerceAtLeast(10)).toDouble()) * 0.25

                if (!hasPersonalHistory) {
                    ScoredAnimeRecommendation(
                        item = candidate,
                        score = qualityPrior + popPrior,
                        reasonLabel = "Top rated & popular"
                    )
                } else {
                    var bestGenreMatch = ""
                    var bestGenreContribution = Double.NEGATIVE_INFINITY
                    var genreScore = 0.0
                    candidate.genres.forEach { g ->
                        val w = profile.genreWeights[g.trim().lowercase()] ?: 0.0
                        genreScore += w
                        if (w > bestGenreContribution) {
                            bestGenreContribution = w
                            bestGenreMatch = g
                        }
                    }
                    var studioScore = 0.0
                    var matchedStudio: String? = null
                    candidate.studios.forEach { st ->
                        val w = profile.studioWeights[st.trim().lowercase()] ?: 0.0
                        studioScore += w
                        if (w > 1.0 && matchedStudio == null) matchedStudio = st
                    }
                    val formatScore = (profile.formatWeights[candidate.format] ?: 0.0).coerceAtMost(2.5)
                    val total = genreScore * 1.1 + studioScore * 0.8 + formatScore + qualityPrior + popPrior
                    val reason = when {
                        matchedStudio != null -> "Studio: $matchedStudio"
                        bestGenreMatch.isNotBlank() && bestGenreContribution > 0 -> "Matches $bestGenreMatch"
                        else -> "High rating match"
                    }
                    ScoredAnimeRecommendation(candidate, total, reason)
                }
            }
            .sortedByDescending { it.score }
            .take(limit)
    }

    fun findSimilarAnime(
        anchor: AnimeCatalogItem,
        candidates: List<AnimeCatalogItem>,
        limit: Int = 12
    ): List<AnimeCatalogItem> {
        val anchorGenres = anchor.genres.map { it.lowercase() }.toSet()
        val anchorStudios = anchor.studios.map { it.lowercase() }.toSet()
        if (anchorGenres.isEmpty() && anchorStudios.isEmpty()) {
            return candidates.filter { it.anilistId != anchor.anilistId }.take(limit)
        }
        return candidates
            .distinctBy { it.anilistId }
            .filter { it.anilistId != anchor.anilistId }
            .mapNotNull { cand ->
                val candGenres = cand.genres.map { it.lowercase() }.toSet()
                val union = (anchorGenres + candGenres).size.coerceAtLeast(1)
                val jaccard = anchorGenres.intersect(candGenres).size.toDouble() / union.toDouble()
                val studioBonus = if (cand.studios.any { it.lowercase() in anchorStudios }) 0.35 else 0.0
                if (jaccard <= 0.0 && studioBonus <= 0.0) return@mapNotNull null
                val formatBonus = if (cand.format == anchor.format) 0.15 else 0.0
                val scoreBonus = ((cand.averageScore ?: 60) / 100.0) * 0.2
                cand to (jaccard * 2.0 + studioBonus + formatBonus + scoreBonus)
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    /**
     * Hidden Gems: strong critic score (>= 76/100) with relatively modest popularity (< 180k).
     */
    fun pickHiddenGems(
        candidates: List<AnimeCatalogItem>,
        excludedIds: Set<Int> = emptySet(),
        limit: Int = 15
    ): List<AnimeCatalogItem> {
        val strict = candidates
            .distinctBy { it.anilistId }
            .filter {
                it.anilistId !in excludedIds &&
                    (it.averageScore ?: 0) >= 76 &&
                    it.popularity in 500..180_000
            }
            .sortedByDescending { (it.averageScore ?: 0) * 1.0 - (it.popularity / 50_000.0) }
        if (strict.size >= 4) return strict.take(limit)
        return candidates
            .distinctBy { it.anilistId }
            .filter { it.anilistId !in excludedIds && (it.averageScore ?: 0) >= 72 }
            .sortedBy { it.popularity }
            .take(limit)
    }

    fun pickRandomAnime(
        candidates: List<AnimeCatalogItem>,
        excludedIds: Set<Int> = emptySet(),
        seed: Long = System.nanoTime()
    ): AnimeCatalogItem? {
        val pool = candidates.filter { it.anilistId !in excludedIds }.ifEmpty { candidates }
        if (pool.isEmpty()) return null
        val rng = kotlin.random.Random(seed)
        return pool[rng.nextInt(pool.size)]
    }

    /**
     * Lightweight fuzzy Levenshtein similarity for typo-tolerant local/cached search suggestions.
     */
    fun levenshteinDistance(a: String, b: String): Int {
        val s1 = a.lowercase().trim()
        val s2 = b.lowercase().trim()
        if (s1 == s2) return 0
        if (s1.isEmpty()) return s2.length
        if (s2.isEmpty()) return s1.length
        val prev = IntArray(s2.length + 1) { it }
        val curr = IntArray(s2.length + 1)
        for (i in 1..s1.length) {
            curr[0] = i
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[s2.length]
    }
}
