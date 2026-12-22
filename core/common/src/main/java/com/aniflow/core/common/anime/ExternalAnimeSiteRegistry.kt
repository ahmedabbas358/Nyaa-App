package com.aniflow.core.common.anime

import com.aniflow.core.common.util.AnimeTitleCleaner
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class ExternalSiteCategory {
    TRACKERS,
    SUBTITLES,
    RELEASES,
    THEMES_INFO
}

data class ExternalAnimeLink(
    val id: String,
    val name: String,
    val badge: String,
    val category: ExternalSiteCategory,
    val url: String,
    val supportsInAppPortal: Boolean = false
)

/**
 * Central registry generating verified deep-links to external anime trackers,
 * subtitle databases (including Arabic/English), release indexers, and OP/ED theme portals.
 */
object ExternalAnimeSiteRegistry {

    fun buildLinksForAnime(
        item: AnimeCatalogItem,
        activeNyaaMirror: String = "https://nyaa.si/"
    ): List<ExternalAnimeLink> {
        val rawTitle = item.titleRomaji.ifBlank { item.displayTitle }
        val cleanTitle = AnimeTitleCleaner.extractCleanAnimeQuery(rawTitle).ifBlank { item.displayTitle }
        val encodedQuery = URLEncoder.encode(cleanTitle, StandardCharsets.UTF_8.name())
        val encodedSlugQuery = encodedQuery.replace("+", "%20")

        val links = mutableListOf<ExternalAnimeLink>()

        // TRACKERS
        if (item.anilistId > 0) {
            links += ExternalAnimeLink(
                id = "anilist",
                name = "AniList",
                badge = "AL",
                category = ExternalSiteCategory.TRACKERS,
                url = "https://anilist.co/anime/${item.anilistId}",
                supportsInAppPortal = false
            )
        }
        val malId = item.malId
        if (malId != null && malId > 0) {
            links += ExternalAnimeLink(
                id = "mal",
                name = "MyAnimeList",
                badge = "MAL",
                category = ExternalSiteCategory.TRACKERS,
                url = "https://myanimelist.net/anime/$malId",
                supportsInAppPortal = false
            )
        }
        links += ExternalAnimeLink(
            id = "livechart",
            name = "LiveChart.me",
            badge = "LC",
            category = ExternalSiteCategory.TRACKERS,
            url = "https://www.livechart.me/search?q=$encodedQuery",
            supportsInAppPortal = true
        )
        links += ExternalAnimeLink(
            id = "anidb",
            name = "AniDB",
            badge = "ADB",
            category = ExternalSiteCategory.TRACKERS,
            url = "https://anidb.net/anime/?adb.search=$encodedQuery&do.search=1",
            supportsInAppPortal = false
        )
        links += ExternalAnimeLink(
            id = "kitsu",
            name = "Kitsu",
            badge = "KT",
            category = ExternalSiteCategory.TRACKERS,
            url = "https://kitsu.app/explore/anime?text=$encodedQuery",
            supportsInAppPortal = false
        )
        links += ExternalAnimeLink(
            id = "simkl",
            name = "Simkl",
            badge = "SK",
            category = ExternalSiteCategory.TRACKERS,
            url = "https://simkl.com/search/?type=anime&q=$encodedQuery",
            supportsInAppPortal = false
        )

        // SUBTITLES
        links += ExternalAnimeLink(
            id = "subdl",
            name = "SubDL (AR/EN)",
            badge = "SUB",
            category = ExternalSiteCategory.SUBTITLES,
            url = "https://subdl.com/search/$encodedSlugQuery",
            supportsInAppPortal = true
        )
        links += ExternalAnimeLink(
            id = "opensubtitles",
            name = "OpenSubtitles",
            badge = "OS",
            category = ExternalSiteCategory.SUBTITLES,
            url = "https://www.opensubtitles.org/en/search2/sublanguageid-ara,eng/moviename-$encodedQuery",
            supportsInAppPortal = false
        )
        links += ExternalAnimeLink(
            id = "jimaku",
            name = "Jimaku",
            badge = "JP",
            category = ExternalSiteCategory.SUBTITLES,
            url = "https://jimaku.cc/?search=$encodedQuery",
            supportsInAppPortal = false
        )

        // RELEASES
        links += ExternalAnimeLink(
            id = "nyaa",
            name = "Nyaa",
            badge = "NY",
            category = ExternalSiteCategory.RELEASES,
            url = UnifiedCategoryBridge.buildNyaaPortalUrl(
                baseMirror = activeNyaaMirror,
                query = cleanTitle,
                categoryCode = "1_2"
            ),
            supportsInAppPortal = true
        )
        links += ExternalAnimeLink(
            id = "animetosho",
            name = "AnimeTosho",
            badge = "AT",
            category = ExternalSiteCategory.RELEASES,
            url = "https://animetosho.org/search?q=$encodedQuery",
            supportsInAppPortal = true
        )
        if (item.anilistId > 0) {
            links += ExternalAnimeLink(
                id = "seadex",
                name = "SeaDex",
                badge = "SDX",
                category = ExternalSiteCategory.RELEASES,
                url = "https://releases.moe/${item.anilistId}",
                supportsInAppPortal = true
            )
        }

        // THEMES & INFO
        links += ExternalAnimeLink(
            id = "animethemes",
            name = "AnimeThemes",
            badge = "OP",
            category = ExternalSiteCategory.THEMES_INFO,
            url = "https://animethemes.moe/search?q=$encodedQuery",
            supportsInAppPortal = false
        )
        links += ExternalAnimeLink(
            id = "youtube_oped",
            name = "YouTube OP/ED",
            badge = "YT",
            category = ExternalSiteCategory.THEMES_INFO,
            url = "https://www.youtube.com/results?search_query=${URLEncoder.encode("$cleanTitle opening ending", StandardCharsets.UTF_8.name())}",
            supportsInAppPortal = false
        )

        return links
    }
}

sealed class ClipboardDetectedAction {
    data class OpenAniListAnime(val anilistId: Int, val rawUrl: String) : ClipboardDetectedAction()
    data class OpenMalAnime(val malId: Int, val rawUrl: String) : ClipboardDetectedAction()
    data class OpenPortalUrl(val url: String, val siteLabel: String) : ClipboardDetectedAction()
    data class StageOrRelayLink(val link: String, val displayLabel: String) : ClipboardDetectedAction()
}

/**
 * Pure-Kotlin detector classifying copied anime URLs, magnet URIs, and standalone infohashes.
 */
object ClipboardLinkDetector {

    private val anilistRegex = Regex("""https?://(?:www\.)?anilist\.co/anime/(\d+)""", RegexOption.IGNORE_CASE)
    private val malRegex = Regex("""https?://(?:www\.)?myanimelist\.net/anime/(\d+)""", RegexOption.IGNORE_CASE)
    private val portalRegex = Regex(
        """https?://(?:www\.)?(nyaa\.si|nyaa\.land|nyaa\.net|nyaa\.iss\.one|animetosho\.org|releases\.moe)(/\S*)?""",
        RegexOption.IGNORE_CASE
    )
    private val hexInfoHashRegex = Regex("""^[0-9a-fA-F]{40}$""")
    private val magnetDnRegex = Regex("""[?&]dn=([^&]+)""", RegexOption.IGNORE_CASE)

    fun detect(rawText: String?): ClipboardDetectedAction? {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty() || text.length > 2000) return null

        if (text.startsWith("magnet:?xt=urn:btih:", ignoreCase = true)) {
            val dn = magnetDnRegex.find(text)?.groupValues?.getOrNull(1)
                ?.let { runCatching { java.net.URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
                ?: "Magnet Link"
            return ClipboardDetectedAction.StageOrRelayLink(link = text, displayLabel = dn.take(64))
        }

        if (hexInfoHashRegex.matches(text)) {
            val hashLower = text.lowercase()
            return ClipboardDetectedAction.StageOrRelayLink(
                link = "magnet:?xt=urn:btih:$hashLower",
                displayLabel = "InfoHash ${hashLower.take(10)}…"
            )
        }

        anilistRegex.find(text)?.let { m ->
            val id = m.groupValues[1].toIntOrNull()
            if (id != null && id > 0) {
                return ClipboardDetectedAction.OpenAniListAnime(anilistId = id, rawUrl = m.value)
            }
        }

        malRegex.find(text)?.let { m ->
            val id = m.groupValues[1].toIntOrNull()
            if (id != null && id > 0) {
                return ClipboardDetectedAction.OpenMalAnime(malId = id, rawUrl = m.value)
            }
        }

        portalRegex.find(text)?.let { m ->
            val host = m.groupValues[1].lowercase()
            val siteLabel = when {
                host.contains("animetosho") -> "AnimeTosho"
                host.contains("releases.moe") -> "SeaDex"
                else -> "Nyaa ($host)"
            }
            return ClipboardDetectedAction.OpenPortalUrl(url = m.value, siteLabel = siteLabel)
        }

        return null
    }
}

data class OrderedRelationItem(
    val relation: AnimeRelationSummary,
    val orderRank: Int,
    val badgeEn: String,
    val badgeAr: String
)

/**
 * Deduplicates and sorts AniList/MAL relations into natural franchise watch order.
 */
object AnimeWatchOrderBuilder {

    fun orderRelations(relations: List<AnimeRelationSummary>): List<OrderedRelationItem> {
        return relations
            .distinctBy { it.item.anilistId }
            .map { rel ->
                val (rank, en, ar) = when (rel.relationType.trim().uppercase()) {
                    "PREQUEL" -> Triple(1, "Watch Before", "شاهد قبله")
                    "PARENT" -> Triple(2, "Main Story", "القصة الرئيسية")
                    "SEQUEL" -> Triple(3, "Next Season", "الموسم التالي")
                    "SIDE_STORY" -> Triple(4, "Side Story", "قصة جانبية")
                    "SPIN_OFF" -> Triple(5, "Spin-off", "عمل فرعي")
                    "ALTERNATIVE" -> Triple(6, "Alternative", "نسخة بديلة")
                    "SUMMARY" -> Triple(7, "Recap", "ملخص")
                    else -> Triple(
                        8,
                        rel.relationType.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                        rel.relationType.replace('_', ' ')
                    )
                }
                OrderedRelationItem(relation = rel, orderRank = rank, badgeEn = en, badgeAr = ar)
            }
            .sortedWith(compareBy<OrderedRelationItem> { it.orderRank }.thenBy { it.relation.item.seasonYear ?: Int.MAX_VALUE })
    }
}
