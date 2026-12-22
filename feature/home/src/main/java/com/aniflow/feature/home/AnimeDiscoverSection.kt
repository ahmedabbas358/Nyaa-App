package com.aniflow.feature.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeHomeFeed
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.common.anime.AnimeRecommendationEngine
import com.aniflow.core.common.anime.CatalogSource
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.AniListRequestGuard
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.EpisodePlaybackProgress
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AnimeHeroCarousel
import com.aniflow.core.ui.components.AnimeHorizontalSection
import com.aniflow.core.ui.components.ContinueWatchingCard
import com.aniflow.core.ui.components.PlatformErrorBanner
import com.aniflow.core.ui.components.formatAiringCountdown
import com.aniflow.core.ui.theme.AniFlowTheme
import kotlinx.coroutines.launch

/**
 * Rich Home Discovery Feed powered by live AniList GraphQL data + local tracking store + recommendation engine.
 * Rendered inside HomeScreen so users can seamlessly switch between "Discover" and "Nyaa Live".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeDiscoverContent(
    onAnimeClick: (Int) -> Unit,
    onExploreWithGenre: (String) -> Unit,
    onExploreWithPreset: (format: String?, status: String?, sort: String?) -> Unit,
    onResumePlayback: (EpisodePlaybackProgress) -> Unit,
    onNavigateToMyAnime: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 24.dp
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()

    var feed by remember { mutableStateOf<AnimeHomeFeed?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val loadFeed: (Boolean) -> Unit = { force ->
        scope.launch {
            isLoading = feed == null
            errorMessage = null
            val res = AnimeCatalogRepository.fetchHomeFeed(context, forceRefresh = force)
            if (res.isSuccess) {
                feed = res.getOrNull()
            } else {
                errorMessage = res.exceptionOrNull()?.message ?: "Failed to load catalog"
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadFeed(false) }

    val trackedStatuses = remember(libState.entries) {
        libState.entries.mapValues { it.value.status }
    }
    val favoriteIds = remember(libState.entries) {
        libState.favoriteEntries.map { it.anilistId }.toSet()
    }
    val allCandidates = remember(feed) {
        feed?.allUniqueItems().orEmpty()
    }
    val recommended = remember(libState.entries, allCandidates) {
        val signals = libState.entries.values.map { it.toSignal() }
        AnimeRecommendationEngine.rankRecommendedForYou(signals, allCandidates, limit = 14)
    }
    val hiddenGems = remember(libState.entries, allCandidates) {
        AnimeRecommendationEngine.pickHiddenGems(allCandidates, excludedIds = libState.entries.keys, limit = 12)
    }
    val becauseAnchor = remember(libState.entries) {
        libState.allEntriesSorted.firstOrNull {
            it.isFavorite || (it.personalScore ?: 0) >= 8 || it.status == AnimeListStatus.COMPLETED
        }
    }
    val becauseItems = remember(becauseAnchor, allCandidates) {
        if (becauseAnchor == null) emptyList()
        else {
            val anchorItem = AnimeCatalogItem(
                anilistId = becauseAnchor.anilistId,
                titleRomaji = becauseAnchor.title,
                genres = becauseAnchor.genres,
                studios = becauseAnchor.studios,
                format = becauseAnchor.format
            )
            AnimeRecommendationEngine.findSimilarAnime(anchorItem, allCandidates, limit = 10)
        }
    }
    val watchingItems = remember(libState.entries) {
        libState.allEntriesSorted
            .filter { it.status == AnimeListStatus.WATCHING || it.status == AnimeListStatus.REWATCHING }
            .map { e ->
                AnimeCatalogItem(
                    anilistId = e.anilistId,
                    malId = e.malId,
                    titleRomaji = e.title,
                    titleNative = e.nativeTitle,
                    coverUrl = e.coverUrl,
                    bannerUrl = e.bannerUrl,
                    format = e.format,
                    episodes = e.totalEpisodes,
                    averageScore = e.averageScore,
                    genres = e.genres,
                    studios = e.studios
                )
            }
    }

    if (isLoading && feed == null) {
        Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
            CircularProgressIndicator(color = colors.primary)
        }
        return
    }

    PullToRefreshBox(
        isRefreshing = isLoading && feed != null,
        onRefresh = { loadFeed(true) },
        modifier = modifier.fillMaxSize()
    ) {
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        val currentSource = feed?.source
        if (currentSource != null && currentSource != CatalogSource.ANILIST_LIVE) {
            val isLiveMal = currentSource == CatalogSource.JIKAN_MAL_LIVE
            item(key = "source_badge") {
                Surface(
                    color = if (isLiveMal) colors.success.copy(alpha = 0.12f) else colors.warning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isLiveMal) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (isLiveMal) colors.success else colors.warning,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(
                                    when {
                                        isLiveMal -> R.string.platform_live_mal_banner
                                        AniListRequestGuard.isAniListInCooldown() || AniListRequestGuard.lastAniListErrorCode == 429 ->
                                            R.string.platform_ratelimit_banner
                                        else -> R.string.platform_offline_banner
                                    }
                                ),
                                fontSize = 11.sp,
                                fontWeight = if (isLiveMal) FontWeight.SemiBold else FontWeight.Normal,
                                color = colors.textPrimary
                            )
                        }
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = colors.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { loadFeed(true) }
                        )
                    }
                }
            }
        }

        if (errorMessage != null && feed == null) {
            item(key = "discover_error") {
                PlatformErrorBanner(
                    message = errorMessage ?: "Network error",
                    onRetry = { loadFeed(true) }
                )
            }
        }

        // 1. Hero Carousel
        val currentFeed = feed
        if (currentFeed != null && currentFeed.heroBanner.isNotEmpty()) {
            item(key = "hero_carousel") {
                AnimeHeroCarousel(
                    items = currentFeed.heroBanner,
                    trackedStatuses = trackedStatuses,
                    onAnimeClick = onAnimeClick,
                    onQuickTrackClick = { anime ->
                        val existing = store.getEntry(anime.anilistId)
                        if (existing == null) {
                            store.setStatus(anime, AnimeListStatus.WATCHING)
                            Toast.makeText(context, "Added to Watching", Toast.LENGTH_SHORT).show()
                        } else {
                            onNavigateToMyAnime()
                        }
                    }
                )
            }
        }

        // 2. Quick Actions Row (Random Pick, Calendar, My Anime, Refresh)
        item(key = "quick_actions") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "qa_random") {
                    Surface(
                        color = colors.primarySubtle,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.clickable {
                            val pick = AnimeRecommendationEngine.pickRandomAnime(allCandidates, libState.entries.keys)
                            if (pick != null) onAnimeClick(pick.anilistId)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.platform_random_anime), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                }
                item(key = "qa_calendar") {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable(onClick = onNavigateToCalendar)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.calendar_title),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
                item(key = "qa_my_anime") {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable(onClick = onNavigateToMyAnime)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${stringResource(R.string.my_anime_title)} (${libState.entries.size})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
                item(key = "qa_refresh") {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable { loadFeed(true) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // 3. Continue Watching (Real Playback Progress)
        if (libState.playbackProgress.isNotEmpty()) {
            item(key = "continue_watching") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.platform_continue_watching),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(libState.playbackProgress, key = { it.mediaKey }) { prog ->
                            ContinueWatchingCard(progress = prog, onResume = { onResumePlayback(prog) })
                        }
                    }
                }
            }
        }

        // 4. Currently Watching (Tracked Library)
        if (watchingItems.isNotEmpty()) {
            item(key = "user_watching") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.my_anime_title),
                    items = watchingItems,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = onNavigateToMyAnime,
                    badgeProvider = { item ->
                        val e = libState.entries[item.anilistId]
                        if (e != null) "EP ${e.watchedEpisodes}/${e.totalEpisodes ?: "?"}" else null
                    }
                )
            }
        }

        // 4b. Airing Soon for You (Watching / Followed with live countdowns)
        val trackedOrFollowedIds = libState.entries.values
            .filter { it.status == AnimeListStatus.WATCHING || it.status == AnimeListStatus.REWATCHING || it.notifyNewEpisodes }
            .map { it.anilistId }
            .toSet() + libState.followedAiringIds
        val airingForYou = allCandidates
            .filter { it.anilistId in trackedOrFollowedIds && it.nextAiringEpisode != null && it.nextAiringAtEpochSec != null }
            .sortedBy { it.nextAiringAtEpochSec ?: Long.MAX_VALUE }
            .take(12)
        if (airingForYou.isNotEmpty()) {
            item(key = "airing_for_you") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.discover_airing_for_you),
                    items = airingForYou,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = onNavigateToCalendar,
                    badgeProvider = { item ->
                        val ep = item.nextAiringEpisode
                        val at = item.nextAiringAtEpochSec
                        if (ep != null && at != null) "EP $ep • ${formatAiringCountdown(at)}" else null
                    }
                )
            }
        }

        // 5. Browse Genres Pills
        item(key = "genres_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.platform_browse_genres),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AnimeCatalogRepository.AVAILABLE_GENRES, key = { it }) { genre ->
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.clickable { onExploreWithGenre(genre) }
                        ) {
                            Text(
                                text = genre,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (currentFeed != null) {
            item(key = "sec_trending") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_trending_now),
                    items = currentFeed.trending,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset(null, null, "TRENDING_DESC") }
                )
            }
            item(key = "sec_season") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_this_season),
                    items = currentFeed.currentSeason,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset(null, "RELEASING", "POPULARITY_DESC") },
                    badgeProvider = { item ->
                        val ep = item.nextAiringEpisode
                        val at = item.nextAiringAtEpochSec
                        if (ep != null && at != null) "EP $ep • ${formatAiringCountdown(at)}" else null
                    }
                )
            }
            if (recommended.isNotEmpty()) {
                item(key = "sec_recommended") {
                    val reasonById = remember(recommended) { recommended.associate { it.item.anilistId to it.reasonLabel } }
                    AnimeHorizontalSection(
                        title = stringResource(R.string.platform_recommended),
                        items = recommended.map { it.item },
                        trackedStatuses = trackedStatuses,
                        favoriteIds = favoriteIds,
                        onAnimeClick = onAnimeClick,
                        badgeProvider = { item -> reasonById[item.anilistId] }
                    )
                }
            }
            if (becauseAnchor != null && becauseItems.isNotEmpty()) {
                item(key = "sec_because") {
                    AnimeHorizontalSection(
                        title = stringResource(R.string.platform_because_you_watched, becauseAnchor.title),
                        items = becauseItems,
                        trackedStatuses = trackedStatuses,
                        favoriteIds = favoriteIds,
                        onAnimeClick = onAnimeClick
                    )
                }
            }
            item(key = "sec_popular") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_popular_all_time),
                    items = currentFeed.popular,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset(null, null, "POPULARITY_DESC") }
                )
            }
            item(key = "sec_top_rated") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_top_rated),
                    items = currentFeed.topRated,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset(null, null, "SCORE_DESC") }
                )
            }
            item(key = "sec_movies") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_movies),
                    items = currentFeed.movies,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset("MOVIE", null, "SCORE_DESC") }
                )
            }
            item(key = "sec_completed") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_completed_hits),
                    items = currentFeed.completedHits,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset("TV", "FINISHED", "POPULARITY_DESC") }
                )
            }
            item(key = "sec_classics") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_classics),
                    items = currentFeed.classics,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick
                )
            }
            if (hiddenGems.isNotEmpty()) {
                item(key = "sec_gems") {
                    AnimeHorizontalSection(
                        title = stringResource(R.string.platform_hidden_gems),
                        items = hiddenGems,
                        trackedStatuses = trackedStatuses,
                        favoriteIds = favoriteIds,
                        onAnimeClick = onAnimeClick
                    )
                }
            }
            item(key = "sec_upcoming") {
                AnimeHorizontalSection(
                    title = stringResource(R.string.platform_upcoming),
                    items = currentFeed.upcoming,
                    trackedStatuses = trackedStatuses,
                    favoriteIds = favoriteIds,
                    onAnimeClick = onAnimeClick,
                    onSeeAllClick = { onExploreWithPreset(null, "NOT_YET_RELEASED", "POPULARITY_DESC") }
                )
            }
        }
    }
    }
}
