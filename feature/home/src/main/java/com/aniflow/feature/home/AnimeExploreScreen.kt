package com.aniflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.anime.AnimeAiringStatus
import com.aniflow.core.common.anime.AnimeCatalogFilter
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeFormat
import com.aniflow.core.common.anime.AnimeRecommendationEngine
import com.aniflow.core.common.anime.AnimeSeason
import com.aniflow.core.common.anime.AnimeSortOption
import com.aniflow.core.common.anime.CatalogSource
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.AniListRequestGuard
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.components.AnimePlatformCard
import com.aniflow.core.ui.components.PlatformErrorBanner
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Full Anime Library & Smart Search Screen (Sections 4 & 5):
 * - Instant debounced search (English / Romaji / Japanese) + persistent search history + fuzzy cached suggestions
 * - Format chips (TV / Movie / OVA / ONA / Special)
 * - Rich Filter Sheet: Genre, Year, Season, Status, Min Score, Sort
 * - Grid / List view toggle + Real infinite pagination ("Load More")
 * - Random Anime picker + 1-tap bridge to Nyaa Torrent Search
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeExploreScreen(
    initialGenre: String? = null,
    initialFormat: String? = null,
    initialStatus: String? = null,
    initialSort: String? = null,
    embeddedInSearchHub: Boolean = false,
    onBack: (() -> Unit)? = null,
    onAnimeClick: (Int) -> Unit,
    onSearchNyaa: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()

    var filter by remember(initialGenre, initialFormat, initialStatus, initialSort) {
        mutableStateOf(
            AnimeCatalogFilter(
                genre = initialGenre?.takeIf { it.isNotBlank() },
                format = initialFormat?.let { f -> AnimeFormat.entries.firstOrNull { it.apiValue == f } },
                status = initialStatus?.let { s -> AnimeAiringStatus.entries.firstOrNull { it.apiValue == s } },
                sort = initialSort?.let { sr -> AnimeSortOption.entries.firstOrNull { it.apiValue == sr } }
                    ?: AnimeSortOption.POPULARITY_DESC
            )
        )
    }
    var queryInput by remember { mutableStateOf(filter.query) }
    var isGridView by remember { mutableStateOf(true) }
    var showFilterSheet by remember { mutableStateOf(false) }

    var items by remember { mutableStateOf<List<AnimeCatalogItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var hasNextPage by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var catalogSource by remember { mutableStateOf(CatalogSource.ANILIST_LIVE) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val loadPage: (Int, Boolean) -> Unit = { targetPage, reset ->
        scope.launch {
            if (reset) {
                isLoading = true
                errorMessage = null
            } else {
                isLoadingMore = true
            }
            val res = AnimeCatalogRepository.exploreCatalog(filter, page = targetPage, perPage = 24, context = context)
            if (res.isSuccess) {
                val p = res.getOrNull()!!
                items = if (reset) p.items else (items + p.items).distinctBy { it.anilistId }
                page = p.currentPage
                hasNextPage = p.hasNextPage
                catalogSource = if (reset) p.source else {
                    if (catalogSource == CatalogSource.CACHE_SNAPSHOT || p.source == CatalogSource.CACHE_SNAPSHOT) {
                        CatalogSource.CACHE_SNAPSHOT
                    } else p.source
                }
            } else if (reset) {
                errorMessage = res.exceptionOrNull()?.message ?: "Failed to load catalog"
            }
            isLoading = false
            isLoadingMore = false
        }
    }

    // Debounce live search query updates
    LaunchedEffect(queryInput) {
        delay(350)
        if (queryInput.trim() != filter.query) {
            filter = filter.copy(query = queryInput.trim())
        }
    }

    LaunchedEffect(filter) {
        loadPage(1, true)
    }

    val trackedStatuses = remember(libState.entries) { libState.entries.mapValues { it.value.status } }
    val favoriteIds = remember(libState.entries) { libState.favoriteEntries.map { it.anilistId }.toSet() }
    val fuzzySuggestions = remember(queryInput, items) {
        val q = queryInput.trim()
        if (q.length < 3 || items.isNotEmpty()) emptyList()
        else AnimeCatalogRepository.getCachedCatalogSnapshot()
            .filter { AnimeRecommendationEngine.levenshteinDistance(q, it.displayTitle.take(q.length + 3)) <= 3 }
            .take(5)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = colors.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
            ) {
                if (!embeddedInSearchHub) {
                    AniScreenHeader(
                        title = stringResource(R.string.explore_title),
                        onBack = onBack,
                        showDivider = false,
                        actions = {
                            IconButton(
                                onClick = {
                                    val pick = AnimeRecommendationEngine.pickRandomAnime(items.ifEmpty { AnimeCatalogRepository.getCachedCatalogSnapshot() })
                                    if (pick != null) onAnimeClick(pick.anilistId)
                                }
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.platform_random_anime), tint = colors.primary)
                            }
                            IconButton(onClick = { isGridView = !isGridView }) {
                                Icon(
                                    imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                    contentDescription = "Toggle Layout",
                                    tint = colors.textPrimary
                                )
                            }
                            IconButton(onClick = { showFilterSheet = true }) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = stringResource(R.string.explore_filters),
                                    tint = if (filter.activeFilterCount > 0) colors.primary else colors.textPrimary
                                )
                            }
                        }
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = if (embeddedInSearchHub) 6.dp else 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = queryInput,
                            onValueChange = { queryInput = it },
                            placeholder = { Text(stringResource(R.string.explore_search_hint), fontSize = 12.5.sp, color = colors.textMuted) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (queryInput.isNotEmpty()) {
                                    IconButton(onClick = { queryInput = ""; filter = filter.copy(query = "") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.textMuted, modifier = Modifier.size(17.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    if (queryInput.isNotBlank()) store.addSearchHistory(queryInput)
                                    filter = filter.copy(query = queryInput.trim())
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.border,
                                focusedContainerColor = colors.surface,
                                unfocusedContainerColor = colors.surface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (embeddedInSearchHub) {
                            IconButton(
                                onClick = {
                                    val pick = AnimeRecommendationEngine.pickRandomAnime(items.ifEmpty { AnimeCatalogRepository.getCachedCatalogSnapshot() })
                                    if (pick != null) onAnimeClick(pick.anilistId)
                                }
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.platform_random_anime), tint = colors.primary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { isGridView = !isGridView }) {
                                Icon(
                                    imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                    contentDescription = "Toggle Layout",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { showFilterSheet = true }) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = stringResource(R.string.explore_filters),
                                    tint = if (filter.activeFilterCount > 0) colors.primary else colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Format chips + Nyaa search bridge
                    val allFormatLabel = stringResource(R.string.relay_filter_all)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item(key = "fmt_all") {
                            FilterChip(
                                selected = filter.format == null,
                                onClick = { filter = filter.copy(format = null) },
                                label = { Text(allFormatLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                        items(listOf(AnimeFormat.TV, AnimeFormat.MOVIE, AnimeFormat.OVA, AnimeFormat.ONA, AnimeFormat.SPECIAL, AnimeFormat.MUSIC), key = { it.name }) { fmt ->
                            val active = filter.format == fmt
                            FilterChip(
                                selected = active,
                                onClick = { filter = filter.copy(format = if (active) null else fmt) },
                                label = { Text(fmt.displayLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                        val bridgeQuery = queryInput.trim().ifBlank { filter.genre.orEmpty() }
                        if (bridgeQuery.isNotBlank()) {
                            item(key = "nyaa_bridge") {
                                Surface(
                                    color = colors.primarySubtle,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clickable { onSearchNyaa(bridgeQuery) }
                                ) {
                                    Text(
                                        text = "Nyaa: \"${bridgeQuery.take(16)}\"",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Recent search history when query empty
                    if (queryInput.isEmpty() && libState.searchHistory.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(libState.searchHistory.take(8), key = { "h_$it" }) { h ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable { queryInput = h; filter = filter.copy(query = h) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.History, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(h, fontSize = 10.5.sp, color = colors.textSecondary, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (catalogSource != CatalogSource.ANILIST_LIVE && items.isNotEmpty()) {
                val isLiveMal = catalogSource == CatalogSource.JIKAN_MAL_LIVE
                Surface(
                    color = if (isLiveMal) colors.success.copy(alpha = 0.12f) else colors.warning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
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
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = colors.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { loadPage(1, true) }
                        )
                    }
                }
            }
            if (errorMessage != null && items.isEmpty()) {
                PlatformErrorBanner(message = errorMessage!!, onRetry = { loadPage(1, true) }, modifier = Modifier.padding(top = 12.dp))
            }
            if (isLoading) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = colors.primary)
                }
            } else if (items.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    AniEmptyState(
                        title = stringResource(R.string.explore_empty_title),
                        description = stringResource(R.string.explore_empty_desc),
                        icon = Icons.Default.Search
                    )
                    if (fuzzySuggestions.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        ) {
                            fuzzySuggestions.take(3).forEach { s ->
                                Surface(
                                    color = colors.primarySubtle,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .clickable { onAnimeClick(s.anilistId) }
                                ) {
                                    Text(s.displayTitle, fontSize = 11.sp, color = colors.primary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!embeddedInSearchHub) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    items(items, key = { it.anilistId }) { anime ->
                        AnimePlatformCard(
                            item = anime,
                            trackedStatus = trackedStatuses[anime.anilistId],
                            isFavorite = anime.anilistId in favoriteIds,
                            onClick = { onAnimeClick(anime.anilistId) }
                        )
                    }
                    if (hasNextPage) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_grid") {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                if (isLoadingMore) CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                                else OutlinedButton(onClick = { loadPage(page + 1, false) }, shape = RoundedCornerShape(50)) {
                                    Text(stringResource(R.string.explore_load_more), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!embeddedInSearchHub) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    items(items, key = { it.anilistId }) { anime ->
                        ExploreListRow(item = anime, onClick = { onAnimeClick(anime.anilistId) })
                    }
                    if (hasNextPage) {
                        item(key = "load_more_list") {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                if (isLoadingMore) CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                                else OutlinedButton(onClick = { loadPage(page + 1, false) }, shape = RoundedCornerShape(50)) {
                                    Text(stringResource(R.string.explore_load_more), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var draft by remember(filter) { mutableStateOf(filter) }
        val years = remember { (LocalDate.now().year + 1 downTo 1995).toList() }
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
            containerColor = colors.background
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.explore_filters), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        OutlinedButton(onClick = { draft = AnimeCatalogFilter(query = draft.query) }, shape = RoundedCornerShape(50)) {
                            Text(stringResource(R.string.explore_reset_filters), fontSize = 11.sp)
                        }
                    }
                }
                item {
                    Text("Sort", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AnimeSortOption.entries, key = { it.name }) { s ->
                            FilterChip(
                                selected = draft.sort == s,
                                onClick = { draft = draft.copy(sort = s) },
                                label = { Text(s.displayLabel, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Text("Genre", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AnimeCatalogRepository.AVAILABLE_GENRES, key = { it }) { g ->
                            val act = draft.genre == g
                            FilterChip(
                                selected = act,
                                onClick = { draft = draft.copy(genre = if (act) null else g) },
                                label = { Text(g, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Text("Status", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(AnimeAiringStatus.RELEASING, AnimeAiringStatus.FINISHED, AnimeAiringStatus.NOT_YET_RELEASED), key = { it.name }) { st ->
                            val act = draft.status == st
                            FilterChip(
                                selected = act,
                                onClick = { draft = draft.copy(status = if (act) null else st) },
                                label = { Text(st.displayLabel, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Text("Season", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AnimeSeason.entries, key = { it.name }) { sn ->
                            val act = draft.season == sn
                            FilterChip(
                                selected = act,
                                onClick = { draft = draft.copy(season = if (act) null else sn) },
                                label = { Text(sn.displayLabel, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Text("Year", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(years, key = { it }) { yr ->
                            val act = draft.year == yr
                            FilterChip(
                                selected = act,
                                onClick = { draft = draft.copy(year = if (act) null else yr) },
                                label = { Text("$yr", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Text("Minimum Score", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(60, 70, 80, 85).forEach { min ->
                            val act = draft.minScorePercent == min
                            FilterChip(
                                selected = act,
                                onClick = { draft = draft.copy(minScorePercent = if (act) null else min) },
                                label = { Text("${min / 10}.0+", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                            )
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            filter = draft
                            showFilterSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Apply Filters", fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ExploreListRow(item: AnimeCatalogItem, onClick: () -> Unit) {
    val colors = AniFlowTheme.colors
    val context = LocalContext.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(item.coverUrl).crossfade(true).build(),
                imageLoader = NyaaFlowImageLoader.get(context),
                contentDescription = item.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(90.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(item.displayTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = buildList {
                    add(item.format.displayLabel)
                    item.seasonYear?.let { add("$it") }
                    item.episodes?.let { add("$it ep") }
                }.joinToString(" • ")
                Text(meta, fontSize = 10.5.sp, color = colors.textMuted)
                if (item.genres.isNotEmpty()) {
                    Text(item.genres.take(3).joinToString(" • "), fontSize = 10.5.sp, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                item.scoreOutOf10?.let { sc ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(String.format(Locale.US, "%.1f", sc), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}
