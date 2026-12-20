package com.aniflow.core.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnimeTitleCleanerTest {

    @Test
    fun `extractCleanAnimeQuery removes groups episodes and codecs cleanly`() {
        assertEquals(
            "Solo Leveling",
            AnimeTitleCleaner.extractCleanAnimeQuery("[SubsPlease] Solo Leveling - 12 (1080p) [9A12B3C4].mkv")
        )
        assertEquals(
            "Frieren Beyond Journey's End",
            AnimeTitleCleaner.extractCleanAnimeQuery("[Judas] Frieren Beyond Journey's End (Season 1) [1080p][HEVC x265 10bit][Dual-Audio][Batch]")
        )
        assertEquals(
            "Dandadan",
            AnimeTitleCleaner.extractCleanAnimeQuery("[Erai-raws] Dandadan S01E05 1080p WEB-DL Multi-Sub")
        )
        assertEquals(
            "One Piece",
            AnimeTitleCleaner.extractCleanAnimeQuery("One.Piece.EP1122.1080p.WEB-DL.mkv")
        )
    }

    @Test
    fun `extractMalId and extractAnilistId parse anime URLs`() {
        assertEquals(
            52991,
            AnimeTitleCleaner.extractMalId("Info: https://myanimelist.net/anime/52991/Sousou_no_Frieren")
        )
        assertNull(AnimeTitleCleaner.extractMalId("https://anilist.co/anime/154587"))
        assertEquals(
            154587,
            AnimeTitleCleaner.extractAnilistId("https://anilist.co/anime/154587/Sousou-no-Frieren")
        )
    }

    @Test
    fun `extractFirstImageUrl extracts markdown html and direct image links ignoring badges`() {
        val desc = """
            ![status](https://img.shields.io/badge/ok-green)
            <img src="https://cdn.myanimelist.net/images/anime/1015/138006.jpg" />
        """.trimIndent()
        assertEquals(
            "https://cdn.myanimelist.net/images/anime/1015/138006.jpg",
            AnimeTitleCleaner.extractFirstImageUrl(desc)
        )
    }

    @Test
    fun `extractSeasonAwareQuery preserves season 2 and above while leaving season 1 clean`() {
        assertEquals(
            "Solo Leveling Season 2",
            AnimeTitleCleaner.extractSeasonAwareQuery("[SubsPlease] Solo Leveling S02E05 (1080p).mkv")
        )
        assertEquals(
            "Jujutsu Kaisen Season 2",
            AnimeTitleCleaner.extractSeasonAwareQuery("[Judas] Jujutsu Kaisen 2nd Season [1080p][HEVC]")
        )
        assertEquals(
            "Dandadan",
            AnimeTitleCleaner.extractSeasonAwareQuery("[Erai-raws] Dandadan S01E05 1080p WEB-DL")
        )
    }

    @Test
    fun `extractAllImageUrls returns ordered deduplicated screenshots ignoring badges`() {
        val desc = """
            ![badge](https://img.shields.io/badge/test-blue)
            <img src="https://example.com/screen1.png" />
            http://example.com/screen2.jpg
            ![dup](https://example.com/screen1.png)
        """.trimIndent()
        assertEquals(
            listOf("https://example.com/screen1.png", "https://example.com/screen2.jpg"),
            AnimeTitleCleaner.extractAllImageUrls(desc)
        )
    }

    @Test
    fun `extractCleanAnimeQuery strips audio channel tokens like AAC2_0 and NF`() {
        assertEquals(
            "The Apothecary Diaries",
            AnimeTitleCleaner.extractCleanAnimeQuery("The Apothecary Diaries NF WEB-DL AAC2.0 (Kusuriya no Hitorigoto, Multi-Sub)")
        )
    }

    @Test
    fun `extractAlternativeTitles extracts latin segments and parenthetical romaji`() {
        val slashAlts = AnimeTitleCleaner.extractAlternativeTitles("[VCB-Studio] 星灵感应 / Hoshikuzu Telepath / 星屑テレパス")
        assertEquals(true, slashAlts.any { it.equals("Hoshikuzu Telepath", ignoreCase = true) })

        val parenAlts = AnimeTitleCleaner.extractAlternativeTitles("The Apothecary Diaries NF WEB-DL AAC2.0 (Kusuriya no Hitorigoto, Multi-Sub)")
        assertEquals(true, parenAlts.any { it.equals("Kusuriya no Hitorigoto", ignoreCase = true) })
    }
}
