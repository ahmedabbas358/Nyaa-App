package com.aniflow.core.common.anime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalEcosystemTest {

    @Test
    fun `registry builds links with and without malId and encodes spaces`() {
        val withMal = AnimeCatalogItem(
            anilistId = 154587,
            malId = 52991,
            titleRomaji = "Sousou no Frieren",
            titleEnglish = "Frieren: Beyond Journey's End"
        )
        val links = ExternalAnimeSiteRegistry.buildLinksForAnime(withMal, "https://nyaa.land/")
        assertTrue(links.any { it.id == "anilist" && it.url == "https://anilist.co/anime/154587" })
        assertTrue(links.any { it.id == "mal" && it.url == "https://myanimelist.net/anime/52991" })
        assertTrue(links.any { it.id == "seadex" && it.url == "https://releases.moe/154587" && it.supportsInAppPortal })
        assertTrue(links.any { it.id == "nyaa" && it.url.startsWith("https://nyaa.land/") })
        assertTrue(links.any { it.id == "subdl" && !it.url.contains(" ") && it.category == ExternalSiteCategory.SUBTITLES })
        assertTrue(links.any { it.id == "animethemes" && it.category == ExternalSiteCategory.THEMES_INFO })

        val withoutMal = withMal.copy(malId = null)
        val linksNoMal = ExternalAnimeSiteRegistry.buildLinksForAnime(withoutMal)
        assertFalse(linksNoMal.any { it.id == "mal" })
        assertTrue(linksNoMal.any { it.id == "anilist" })
    }

    @Test
    fun `clipboard detector identifies urls magnets hashes and ignores noise`() {
        val al = ClipboardLinkDetector.detect("Check https://anilist.co/anime/21/One-Piece/ today")
        assertTrue(al is ClipboardDetectedAction.OpenAniListAnime && al.anilistId == 21)

        val mal = ClipboardLinkDetector.detect("https://myanimelist.net/anime/16498/Shingeki_no_Kyojin")
        assertTrue(mal is ClipboardDetectedAction.OpenMalAnime && mal.malId == 16498)

        val nyaa = ClipboardLinkDetector.detect("https://nyaa.si/view/1901234")
        assertTrue(nyaa is ClipboardDetectedAction.OpenPortalUrl && nyaa.siteLabel.contains("Nyaa"))

        val tosho = ClipboardLinkDetector.detect("https://animetosho.org/search?q=frieren")
        assertTrue(tosho is ClipboardDetectedAction.OpenPortalUrl && tosho.siteLabel == "AnimeTosho")

        val magnet = ClipboardLinkDetector.detect("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Frieren+01")
        assertTrue(magnet is ClipboardDetectedAction.StageOrRelayLink && magnet.displayLabel == "Frieren 01")

        val hash = ClipboardLinkDetector.detect("ABCDEF0123456789ABCDEF0123456789ABCDEF01")
        assertTrue(hash is ClipboardDetectedAction.StageOrRelayLink && hash.link.startsWith("magnet:?xt=urn:btih:abcdef"))

        assertNull(ClipboardLinkDetector.detect("Just a normal sentence"))
        assertNull(ClipboardLinkDetector.detect("   "))
    }

    @Test
    fun `watch order builder deduplicates and ranks prequel before sequel before summary`() {
        val relations = listOf(
            AnimeRelationSummary("SUMMARY", AnimeCatalogItem(anilistId = 4, titleRomaji = "Recap Movie")),
            AnimeRelationSummary("SIDE_STORY", AnimeCatalogItem(anilistId = 3, titleRomaji = "OVA")),
            AnimeRelationSummary("SEQUEL", AnimeCatalogItem(anilistId = 2, titleRomaji = "Season 2")),
            AnimeRelationSummary("PREQUEL", AnimeCatalogItem(anilistId = 1, titleRomaji = "Season 1")),
            AnimeRelationSummary("SEQUEL", AnimeCatalogItem(anilistId = 2, titleRomaji = "Season 2 Duplicate"))
        )
        val ordered = AnimeWatchOrderBuilder.orderRelations(relations)
        assertEquals(listOf(1, 2, 3, 4), ordered.map { it.relation.item.anilistId })
        assertEquals("Watch Before", ordered.first().badgeEn)
        assertEquals("الموسم التالي", ordered[1].badgeAr)
    }

    @Test
    fun `aniskip parser handles valid found false and boundary checks`() {
        val raw = """
            {
              "found": true,
              "results": [
                {"skipType":"ed","interval":{"startTime":1320.0,"endTime":1410.0},"episodeLength":1420.0},
                {"skipType":"op","interval":{"startTime":90.0,"endTime":180.0},"episodeLength":1420.0}
              ]
            }
        """.trimIndent()
        val parsed = AniSkipJsonParser.parse(raw)
        assertEquals(2, parsed.size)
        assertEquals(AniSkipType.OP, parsed[0].type)
        assertTrue(parsed[0].containsMs(95_000L))
        assertFalse(parsed[0].containsMs(89_000L))
        assertFalse(parsed[0].containsMs(180_000L))

        assertTrue(AniSkipJsonParser.parse("""{"found":false,"results":[]}""").isEmpty())
        assertTrue(AniSkipJsonParser.parse("not json").isEmpty())
    }

    @Test
    fun `seadex parser extracts expanded torrent picks sorted by best`() {
        val raw = """
            {
              "items": [
                {
                  "alID": 154587,
                  "notes": "Cleanest encode",
                  "expand": {
                    "trs": [
                      {"releaseGroup":"Erai-raws","infoHash":"bbb","isBest":false,"dualAudio":false,"tracker":"Nyaa"},
                      {"releaseGroup":"Vodes","infoHash":"aaa","isBest":true,"dualAudio":true,"tracker":"Nyaa"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val picks = SeaDexJsonParser.parse(raw)
        assertEquals(2, picks.size)
        assertEquals("Vodes", picks.first().releaseGroup)
        assertTrue(picks.first().isBest)
        assertTrue(picks.first().isDualAudio)
        assertEquals("Cleanest encode", picks.first().notes)
        assertTrue(SeaDexJsonParser.parse("{bad").isEmpty())
    }

    @Test
    fun `jikan episode guide parser reads filler recap and pagination`() {
        val raw = """
            {
              "pagination": {"has_next_page": true},
              "data": [
                {"mal_id": 1, "title": "The End", "aired": "2023-09-29T00:00:00+00:00", "filler": false, "recap": false, "score": 4.8},
                {"mal_id": 2, "title": "Beach Day", "aired": "2023-10-06T00:00:00+00:00", "filler": true, "recap": false}
              ]
            }
        """.trimIndent()
        val page = JikanEpisodeGuideParser.parsePage(raw)
        assertTrue(page.hasNextPage)
        assertEquals(2, page.entries.size)
        val ep1 = page.entries[1]
        assertNotNull(ep1)
        assertEquals("2023-09-29", ep1?.airedDate)
        assertFalse(ep1?.isFiller == true)
        assertTrue(page.entries[2]?.isFiller == true)
        assertTrue(JikanEpisodeGuideParser.parsePage(null).entries.isEmpty())
    }
}
