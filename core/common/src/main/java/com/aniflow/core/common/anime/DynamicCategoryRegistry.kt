package com.aniflow.core.common.anime

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DynamicCategoryOverride(
    val code: String,
    val parentCode: String? = null,
    val labelEn: String,
    val labelAr: String,
    val qbitCategory: String = "Nyaa",
    val enabled: Boolean = true,
    val resultCount: Int? = null
)

/**
 * Dynamic Category Registry keeping Nyaa torrent categories completely distinct from MAL genres.
 * Supports:
 * - Runtime category updates via JSON without rebuilding the app
 * - Hiding unused categories & pinning favorite categories
 * - Per-category result counts when provided by the indexer
 */
class DynamicCategoryRegistry(
    initialSpecs: List<NyaaCategorySpec> = UnifiedCategoryBridge.ALL_NYAA_CATEGORIES
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val specs = LinkedHashMap<String, NyaaCategorySpec>()
    private val hiddenCodes = mutableSetOf<String>()
    private val favoriteCodes = linkedSetOf("1_2", "1_0", "2_1", "3_1")
    private val resultCounts = mutableMapOf<String, Int>()

    init {
        initialSpecs.forEach { specs[it.code] = it }
    }

    fun allCategories(includeHidden: Boolean = false): List<NyaaCategorySpec> =
        specs.values.filter { includeHidden || it.code !in hiddenCodes }

    fun parentCategories(includeHidden: Boolean = false): List<NyaaCategorySpec> =
        allCategories(includeHidden).filter { it.isParent }

    fun subcategoriesOf(parentOrChildCode: String, includeHidden: Boolean = false): List<NyaaCategorySpec> {
        val current = specs[parentOrChildCode] ?: return emptyList()
        val rootCode = current.parentCode ?: current.code
        if (rootCode == "0_0") return emptyList()
        return allCategories(includeHidden).filter { it.code == rootCode || it.parentCode == rootCode }
    }

    fun setHidden(code: String, hidden: Boolean) {
        if (code == "0_0") return // Keep All Categories always reachable
        if (hidden) hiddenCodes.add(code) else hiddenCodes.remove(code)
    }

    fun isHidden(code: String): Boolean = code in hiddenCodes

    fun setFavorite(code: String, favorite: Boolean) {
        if (favorite && specs.containsKey(code)) favoriteCodes.add(code) else favoriteCodes.remove(code)
    }

    fun favoriteCategories(): List<NyaaCategorySpec> =
        favoriteCodes.mapNotNull { specs[it] }.filter { it.code !in hiddenCodes }

    fun updateResultCount(code: String, count: Int) {
        resultCounts[code] = count.coerceAtLeast(0)
    }

    fun getResultCount(code: String): Int? = resultCounts[code]

    /**
     * Merges updated category definitions from JSON without requiring an app rebuild.
     */
    fun applyJsonOverrides(rawJson: String): Result<Int> = runCatching {
        val overrides = json.decodeFromString<List<DynamicCategoryOverride>>(rawJson)
        var applied = 0
        for (o in overrides) {
            if (o.code.isBlank()) continue
            val spec = NyaaCategorySpec(
                code = o.code.trim(),
                parentCode = o.parentCode?.takeIf { it.isNotBlank() },
                labelEn = o.labelEn,
                labelAr = o.labelAr,
                shortLabelEn = o.labelEn.substringAfter(" - "),
                shortLabelAr = o.labelAr.substringAfter(" - "),
                qbitCategory = o.qbitCategory,
                supportsEpisodeGrouping = o.code.startsWith("1_")
            )
            specs[spec.code] = spec
            if (!o.enabled) hiddenCodes.add(spec.code) else hiddenCodes.remove(spec.code)
            o.resultCount?.let { resultCounts[spec.code] = it.coerceAtLeast(0) }
            applied++
        }
        applied
    }
}
