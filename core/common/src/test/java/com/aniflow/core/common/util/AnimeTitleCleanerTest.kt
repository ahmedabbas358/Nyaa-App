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
}
