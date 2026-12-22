package com.aniflow.core.common.anime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MalAndCategoryBridgeTest {

    @Test
    fun all24NyaaCategoriesAndSubcategories_areMappedWithBilingualAndQbitLabels() {
        assertEquals(24, UnifiedCategoryBridge.ALL_NYAA_CATEGORIES.size)
        // 0_0 + 6 parents (1_0..6_0)
        assertEquals(7, UnifiedCategoryBridge.PARENT_NYAA_CATEGORIES.size)

        val expectedCodes = listOf(
            "0_0",
            "1_0", "1_1", "1_2", "1_3", "1_4",
            "2_0", "2_1", "2_2",
            "3_0", "3_1", "3_2", "3_3",
            "4_0", "4_1", "4_2", "4_3", "4_4",
            "5_0", "5_1", "5_2",
            "6_0", "6_1", "6_2"
        )
        assertEquals(expectedCodes.toSet(), UnifiedCategoryBridge.ALL_NYAA_CATEGORIES.map { it.code }.toSet())

        for (spec in UnifiedCategoryBridge.ALL_NYAA_CATEGORIES) {
            assertTrue("Missing EN label for ${spec.code}", spec.labelEn.isNotBlank())
            assertTrue("Missing AR label for ${spec.code}", spec.labelAr.isNotBlank())
            assertTrue("Missing qBit category for ${spec.code}", spec.qbitCategory.isNotBlank())
        }

        assertEquals(listOf("1_0", "1_2", "1_3", "1_4", "1_1"), UnifiedCategoryBridge.subcategoriesOf("1_2").map { it.code })
        assertEquals("4_0", UnifiedCategoryBridge.parentCodeOf("4_2"))
        assertTrue(UnifiedCategoryBridge.subcategoriesOf("0_0").isEmpty())
        assertEquals("Manga", UnifiedCategoryBridge.qbitCategoryForNyaa("3_1"))
    }

    @Test
    fun genreBridgeAndFormatMapping_mapOfficialMalIdsToAnilistAndNyaa() {
        assertEquals(1, UnifiedCategoryBridge.toMalGenreId("Action"))
        assertEquals("Thriller", UnifiedCategoryBridge.toAnilistGenreName("41"))
        assertEquals("Fantasy", UnifiedCategoryBridge.toAnilistGenreName("Isekai"))
        assertNull(UnifiedCategoryBridge.toAnilistGenreName("27")) // Shounen demographic
        assertEquals(AnimeFormat.MOVIE, UnifiedCategoryBridge.formatFromMalMediaType("movie"))
        assertEquals(AnimeFormat.MUSIC, UnifiedCategoryBridge.formatFromMalMediaType("music"))
        assertEquals("tv", UnifiedCategoryBridge.malMediaTypeFromFormat(AnimeFormat.TV_SHORT))
        assertEquals(AnimeAiringStatus.RELEASING, UnifiedCategoryBridge.airingStatusFromMal("currently_airing"))
        assertEquals("1_1", UnifiedCategoryBridge.defaultNyaaCategoryForAnime(AnimeFormat.MUSIC, listOf("Music")))
        assertEquals("1_2", UnifiedCategoryBridge.defaultNyaaCategoryForAnime(AnimeFormat.TV))
    }

    @Test
    fun queryBuilder_buildsEpisodeBatchAndMoviePlans() {
        val show = AnimeCatalogItem(
            anilistId = 154587,
            titleRomaji = "Sousou no Frieren",
            titleEnglish = "Frieren: Beyond Journey's End",
            format = AnimeFormat.TV,
            seasonYear = 2023
        )
        val epPlan = UnifiedCategoryBridge.buildNyaaSearchPlan(show, episodeNumber = 5)
        assertEquals("Sousou no Frieren 05", epPlan.primaryQuery)
        assertEquals("1_2", epPlan.categoryCode)
        assertTrue(epPlan.alternativeQueries.any { it.contains("Frieren") && it.contains("05") })
        assertTrue(epPlan.alternativeQueries.contains("Sousou no Frieren"))

        val batchPlan = UnifiedCategoryBridge.buildNyaaSearchPlan(show, preferBatch = true)
        assertEquals("Sousou no Frieren Batch", batchPlan.primaryQuery)
        assertTrue(batchPlan.preferBatch)

        val portalUrl = UnifiedCategoryBridge.buildNyaaPortalUrl("https://nyaa.si/", "Frieren 05", categoryCode = "1_2")
        assertTrue(portalUrl.startsWith("https://nyaa.si/?f=0&c=1_2&q=Frieren+05"))
    }

    @Test
    fun malPkceHelper_usesPlainMethodAndParsesCallback() {
        val verifier = MalPkceHelper.generateCodeVerifier(64)
        assertTrue(verifier.length in 43..128)
        val state = MalPkceHelper.generateState()
        assertTrue(state.length in 43..128)

        val authUrl = MalPkceHelper.buildAuthorizeUrl(
            clientId = "abc123",
            redirectUri = "nyaaflow://mal-auth",
            codeVerifier = verifier,
            state = state
        )
        assertTrue(authUrl.contains("code_challenge_method=plain"))
        assertTrue(authUrl.contains("code_challenge=$verifier"))
        assertTrue(authUrl.contains("state=$state"))

        val ok = MalPkceHelper.parseCallbackQuery("nyaaflow://mal-auth?code=AUTH_CODE_99&state=$state")
        assertEquals("AUTH_CODE_99", ok.code)
        assertEquals(state, ok.state)
        assertNull(ok.error)

        val err = MalPkceHelper.parseCallbackQuery("nyaaflow://mal-auth?error=access_denied")
        assertEquals("access_denied", err.error)
        assertNull(err.code)
    }

    @Test
    fun malSyncEngine_resolvesConflictsAndRewatchingMapping() {
        val localNewer = MalLocalEntrySnapshot(
            anilistId = 1, malId = 100, title = "Show A",
            status = AnimeListStatus.REWATCHING, watchedEpisodes = 5,
            personalScore = 9, rewatchCount = 1, notes = "Great",
            updatedAtMs = 2000L, malDirty = true
        )
        val remoteOlder = MalListEntry(
            malId = 100, title = "Show A", status = MalListStatus.WATCHING,
            isRewatching = false, watchedEpisodes = 3, personalScore = 8,
            updatedAtMs = 1000L
        )
        val remoteNewer = MalListEntry(
            malId = 200, title = "Show B", status = MalListStatus.COMPLETED,
            watchedEpisodes = 12, personalScore = 10, updatedAtMs = 5000L
        )
        val localOlder = MalLocalEntrySnapshot(
            anilistId = 2, malId = 200, title = "Show B",
            status = AnimeListStatus.WATCHING, watchedEpisodes = 8,
            personalScore = 8, rewatchCount = 0, notes = "", updatedAtMs = 1000L
        )
        val remoteOnly = MalListEntry(malId = 300, title = "Show C", status = MalListStatus.PLAN_TO_WATCH)
        val localOnly = MalLocalEntrySnapshot(
            anilistId = 4, malId = 400, title = "Show D",
            status = AnimeListStatus.ON_HOLD, watchedEpisodes = 2,
            personalScore = null, rewatchCount = 0, notes = "", updatedAtMs = 1000L
        )
        val localSynced = MalLocalEntrySnapshot(
            anilistId = 5, malId = 500, title = "Show E",
            status = AnimeListStatus.DROPPED, watchedEpisodes = 1,
            personalScore = 4, rewatchCount = 0, notes = "Meh", updatedAtMs = 1000L
        )
        val remoteSame = MalListEntry(
            malId = 500, title = "Show E", status = MalListStatus.DROPPED,
            watchedEpisodes = 1, personalScore = 4, rewatchCount = 0, comments = "Meh", updatedAtMs = 1000L
        )

        val latestPlan = MalSyncEngine.computePlan(
            localEntries = listOf(localNewer, localOlder, localOnly, localSynced),
            remoteEntries = listOf(remoteOlder, remoteNewer, remoteOnly, remoteSame),
            direction = MalSyncDirection.BIDIRECTIONAL,
            conflictPolicy = MalConflictPolicy.LATEST_WINS
        )
        assertEquals(setOf(200, 300), latestPlan.toPull.map { it.malId }.toSet())
        assertEquals(setOf(100, 400), latestPlan.toPush.map { it.malId }.toSet())
        assertEquals(1, latestPlan.unchangedCount)

        val localWins = MalSyncEngine.computePlan(
            localEntries = listOf(localOlder),
            remoteEntries = listOf(remoteNewer),
            conflictPolicy = MalConflictPolicy.LOCAL_WINS
        )
        assertEquals(listOf(200), localWins.toPush.map { it.malId })
        assertTrue(localWins.toPull.isEmpty())

        val remoteWins = MalSyncEngine.computePlan(
            localEntries = listOf(localNewer),
            remoteEntries = listOf(remoteOlder),
            conflictPolicy = MalConflictPolicy.REMOTE_WINS
        )
        assertEquals(listOf(100), remoteWins.toPull.map { it.malId })
        assertTrue(remoteWins.toPush.isEmpty())

        val (malStatus, rewatching) = MalListStatus.fromLocal(AnimeListStatus.REWATCHING)
        assertEquals(MalListStatus.WATCHING, malStatus)
        assertTrue(rewatching)
        assertEquals(AnimeListStatus.REWATCHING, malStatus.toLocalStatus(isRewatching = true))
        assertFalse(MalAuthToken("a", "r", expiresAtEpochMs = System.currentTimeMillis() + 600_000L).isExpired())
    }

    @Test
    fun malXmlCodec_roundTripsTitlesScoresRewatchAndSpecialChars() {
        val entries = listOf(
            MalLocalEntrySnapshot(
                anilistId = 1,
                malId = 52991,
                title = "Frieren: Beyond Journey's End & More <S1>",
                totalEpisodes = 28,
                status = AnimeListStatus.REWATCHING,
                watchedEpisodes = 10,
                personalScore = 10,
                rewatchCount = 1,
                notes = "Masterpiece! ]]> test",
                updatedAtMs = 1000L
            ),
            MalLocalEntrySnapshot(
                anilistId = 2,
                malId = 5114,
                title = "Fullmetal Alchemist: Brotherhood",
                totalEpisodes = 64,
                status = AnimeListStatus.COMPLETED,
                watchedEpisodes = 64,
                personalScore = 9,
                rewatchCount = 0,
                notes = "",
                updatedAtMs = 1000L
            )
        )
        val xml = MalXmlCodec.exportToXml("ahmed&co", entries)
        assertTrue(xml.contains("ahmed&amp;co"))
        assertTrue(xml.contains("<user_total_anime>2</user_total_anime>"))

        val parsed = MalXmlCodec.importFromXml(xml)
        assertEquals(2, parsed.size)
        val first = parsed.first { it.malId == 52991 }
        assertNotNull(first)
        assertEquals("Frieren: Beyond Journey's End & More <S1>", first.title)
        assertEquals(AnimeListStatus.REWATCHING, first.localStatus)
        assertEquals(10, first.watchedEpisodes)
        assertEquals(10, first.personalScore)
        assertEquals(1, first.rewatchCount)
        assertTrue(first.comments.contains("Masterpiece!"))
    }
}
