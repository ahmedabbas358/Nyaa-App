package com.aniflow.feature.search

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.anime.SearchOmniboxCommand
import com.aniflow.core.common.anime.SearchOmniboxParser
import com.aniflow.core.common.anime.TraceMoeMatch
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.ExternalIntegrationsRepository
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.FeedDisplayMode
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.aniflow.core.ui.settings.SavedFavoriteRelease
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.util.TorrentClientBridge
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniErrorState
import com.aniflow.core.ui.components.AniSkeletonList
import com.aniflow.core.ui.components.BentoPillChip
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.util.AnimeArtworkRepository
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkBackground
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.DarkSurfaceVariant
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.PrimaryIndigo
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.TextSecondary
import com.aniflow.domain.search.model.SearchResultItem
import com.aniflow.domain.valueobject.SortDirection
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.feature.search.components.AdvancedFilterBuilderSheet
import com.aniflow.feature.search.components.EpisodeBatchSelectionSheet
import com.aniflow.feature.search.components.ReleaseComparisonSheet
import com.aniflow.feature.search.components.SearchPosterGridItem
import com.aniflow.feature.search.components.SearchResultRow
import com.aniflow.feature.search.components.SearchSuggestionsView

/**
 * SearchScreen — Discovery interface for Nyaa releases.
 *
 * Features:
 * - Smart suggestions and recency ranking
 * - Advanced filter builder
 * - Multi-release comparison
 * - Batch episode download
 * - Adaptive layout (phone + tablet)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    stagedReleaseIds: Set<String> = emptySet(),
    onAnimeClick: (String) -> Unit = {},
    onReleaseClick: (String) -> Unit = {},
    onOpenPortal: (String?) -> Unit = {},
    onBack: (() -> Unit)? = null,
    onAnimeCatalogClick: ((Int) -> Unit)? = null,
    onExploreGenre: ((String) -> Unit)? = null,
    catalogTabContent: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val brokerPrefs = remember { AppBrokerPreferences.getInstance(context) }
    val collectionsStore = remember { UserCollectionsStore.getInstance(context) }
    val collectionsState by collectionsStore.state.collectAsState()
    val brokerSettings by brokerPrefs.state.collectAsState()
    val colors = AniFlowTheme.colors
    val activeBaseMirror = brokerSettings.nyaaMirrorUrl.trimEnd('/')
    val bottomDockPadding = LocalBottomBarPadding.current
    val activeSearchTab = if (catalogTabContent != null) brokerSettings.searchDefaultTab else 0
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showVisualSearchSheet by remember { mutableStateOf(false) }
    var isVisualSearching by remember { mutableStateOf(false) }
    var visualMatches by remember { mutableStateOf<List<TraceMoeMatch>>(emptyList()) }
    var visualSearchError by remember { mutableStateOf<String?>(null) }

    val visualImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            showVisualSearchSheet = true
            isVisualSearching = true
            visualSearchError = null
            visualMatches = emptyList()
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val decoded = BitmapFactory.decodeStream(stream) ?: return@use null
                            val maxSide = 1024
                            val scale = (maxSide.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1)).coerceAtMost(1f)
                            val scaled = if (scale < 1f) {
                                Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
                            } else decoded
                            ByteArrayOutputStream().use { out ->
                                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                                out.toByteArray()
                            }
                        }
                    }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    visualSearchError = "Could not read image"
                    isVisualSearching = false
                    return@launch
                }
                val res = ExternalIntegrationsRepository.searchAnimeByScreenshot(bytes, "image/jpeg")
                res.onSuccess { visualMatches = it }.onFailure { visualSearchError = it.message }
                isVisualSearching = false
            }
        }
    }

    // IME-safe local text buffer: never fights Android composing spans on spacebar!
    var localQuery by rememberSaveable { mutableStateOf(uiState.query) }
    LaunchedEffect(uiState.querySyncToken) {
        localQuery = uiState.query
    }

    LaunchedEffect(uiState.results) {
        if (uiState.results.isNotEmpty() && brokerSettings.fetchAnimeArtwork) {
            val titles = uiState.results.take(24).mapNotNull { item ->
                when (item) {
                    is SearchResultItem.ReleaseResult -> item.animeTitle?.takeIf { it.isNotBlank() } ?: item.title
                    is SearchResultItem.GroupedAnimeResult -> item.title
                    is SearchResultItem.AnimeResult -> item.title
                    else -> null
                }
            }
            AnimeArtworkRepository.prefetchTitles(context, titles)
        }
    }
    val hasActiveAdvancedFilters = remember(uiState.filterSelection) {
        val f = uiState.filterSelection
        !f.resolution.isNullOrBlank() || !f.codec.isNullOrBlank() || !f.audioLanguage.isNullOrBlank() ||
            !f.subtitleLanguage.isNullOrBlank() || f.isBatchOnly || f.minSeeds != null || !f.source.isNullOrBlank()
    }
    var showMultiRelayModal by remember { mutableStateOf(false) }
    var directRelayRelease by remember { mutableStateOf<SearchResultItem.ReleaseResult?>(null) }

    val isArabicLocale = remember { java.util.Locale.getDefault().language == "ar" }
    val parentNyaaCategories = remember { com.aniflow.core.common.anime.UnifiedCategoryBridge.PARENT_NYAA_CATEGORIES }
    val activeParentCode = remember(uiState.nyaaCategoryCode) {
        com.aniflow.core.common.anime.UnifiedCategoryBridge.parentCodeOf(uiState.nyaaCategoryCode)
    }
    val activeSubcategories = remember(activeParentCode) {
        com.aniflow.core.common.anime.UnifiedCategoryBridge.subcategoriesOf(activeParentCode)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .statusBarsPadding()
                ) {
                    if (catalogTabContent != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            listOf(
                                0 to stringResource(R.string.search_tab_nyaa),
                                1 to stringResource(R.string.search_tab_catalog)
                            ).forEach { (idx, label) ->
                                val active = activeSearchTab == idx
                                Surface(
                                    color = if (active) colors.primary else colors.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { brokerPrefs.setSearchDefaultTab(idx) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) colors.onPrimary else colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeSearchTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = if (catalogTabContent != null) 4.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (catalogTabContent == null && onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = localQuery,
                                onValueChange = { next ->
                                    localQuery = next
                                    viewModel.onEvent(SearchUiEvent.QueryChanged(next))
                                },
                                placeholder = {
                                    Text(
                                        stringResource(R.string.search_hint),
                                        style = AppTypography.Caption,
                                        color = colors.textMuted,
                                        maxLines = 1
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.primary, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (localQuery.trim().isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    collectionsStore.addSavedSearch(
                                                        query = localQuery,
                                                        categoryCode = uiState.nyaaCategoryCode,
                                                        filterMode = uiState.nyaaFilterMode
                                                    )
                                                    Toast.makeText(context, "Saved search: ${localQuery.trim()}", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Search", tint = colors.primary, modifier = Modifier.size(19.dp))
                                            }
                                            IconButton(onClick = {
                                                localQuery = ""
                                                viewModel.onEvent(SearchUiEvent.ClearQuery)
                                            }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textMuted)
                                            }
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = AppTypography.Body.copy(fontSize = 14.sp, color = colors.textPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        when (val cmd = SearchOmniboxParser.parse(localQuery)) {
                                            is SearchOmniboxCommand.FilterUploader -> {
                                                localQuery = ""
                                                viewModel.searchByUploader(cmd.uploader)
                                            }
                                            is SearchOmniboxCommand.FilterGenre -> {
                                                localQuery = ""
                                                onExploreGenre?.invoke(cmd.genre)
                                            }
                                            is SearchOmniboxCommand.JumpAniListId -> {
                                                onAnimeCatalogClick?.invoke(cmd.anilistId)
                                            }
                                            is SearchOmniboxCommand.JumpMalId -> {
                                                scope.launch {
                                                    val alId = ExternalIntegrationsRepository.resolveMalIdToAnilistId(cmd.malId)
                                                    if (alId != null) onAnimeCatalogClick?.invoke(alId)
                                                }
                                            }
                                            null -> viewModel.onEvent(SearchUiEvent.SubmitSearch)
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(50),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = colors.border,
                                    focusedContainerColor = colors.surface,
                                    unfocusedContainerColor = colors.surface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            )

                            IconButton(
                                onClick = { visualImagePicker.launch("image/*") },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.primarySubtle)
                                    .border(1.dp, colors.primary.copy(alpha = 0.45f), CircleShape)
                            ) {
                                Icon(
                                    Icons.Default.ImageSearch,
                                    contentDescription = stringResource(R.string.search_visual_btn),
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val nextMode = when (brokerSettings.feedDisplayMode) {
                                        FeedDisplayMode.PosterCards -> FeedDisplayMode.PosterGrid
                                        FeedDisplayMode.PosterGrid -> FeedDisplayMode.CompactList
                                        FeedDisplayMode.CompactList -> FeedDisplayMode.PosterCards
                                    }
                                    brokerPrefs.setFeedDisplayMode(nextMode)
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.surface)
                                    .border(1.dp, colors.border, CircleShape)
                            ) {
                                val viewIcon = when (brokerSettings.feedDisplayMode) {
                                    FeedDisplayMode.PosterCards -> Icons.Default.ViewAgenda
                                    FeedDisplayMode.PosterGrid -> Icons.Default.GridView
                                    FeedDisplayMode.CompactList -> Icons.AutoMirrored.Filled.ViewList
                                }
                                Icon(viewIcon, contentDescription = "Cycle View Mode", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = {
                                    val portalUrl = if (uiState.selectedUploaderFilter != null) {
                                        "$activeBaseMirror/user/${uiState.selectedUploaderFilter}"
                                    } else if (uiState.query.isNotBlank()) {
                                        "$activeBaseMirror/?f=${uiState.nyaaFilterMode}&c=${uiState.nyaaCategoryCode}&q=${java.net.URLEncoder.encode(uiState.query, "UTF-8")}"
                                    } else {
                                        "$activeBaseMirror/?f=${uiState.nyaaFilterMode}&c=${uiState.nyaaCategoryCode}"
                                    }
                                    onOpenPortal(portalUrl)
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.surface)
                                    .border(1.dp, colors.border, CircleShape)
                            ) {
                                Icon(Icons.Default.Public, contentDescription = "Open in Live Portal", tint = colors.primary, modifier = Modifier.size(18.dp))
                            }

                            Box(contentAlignment = Alignment.TopEnd) {
                                IconButton(
                                    onClick = { viewModel.onEvent(SearchUiEvent.SetFilterSheetVisible(true)) },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.surface)
                                        .border(1.dp, if (hasActiveAdvancedFilters) colors.primary else colors.border, CircleShape)
                                ) {
                                    Icon(Icons.Default.FilterList, contentDescription = "Filters", tint = if (hasActiveAdvancedFilters) colors.primary else colors.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                if (hasActiveAdvancedFilters) {
                                    Box(
                                        modifier = Modifier
                                            .padding(2.dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            containerColor = colors.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (activeSearchTab == 1 && catalogTabContent != null) {
                    catalogTabContent(Modifier.weight(1f).fillMaxWidth())
                    return@Column
                }

                // Omnibox direct jump pill for al:ID / mal:ID / #Genre
                val omniboxCmd = remember(localQuery) { SearchOmniboxParser.parse(localQuery) }
                if (omniboxCmd is SearchOmniboxCommand.JumpAniListId ||
                    omniboxCmd is SearchOmniboxCommand.JumpMalId ||
                    omniboxCmd is SearchOmniboxCommand.FilterGenre
                ) {
                    val chipLabel = when (omniboxCmd) {
                        is SearchOmniboxCommand.JumpAniListId -> stringResource(R.string.search_omnibox_jump_al, omniboxCmd.anilistId)
                        is SearchOmniboxCommand.JumpMalId -> stringResource(R.string.search_omnibox_jump_mal, omniboxCmd.malId)
                        is SearchOmniboxCommand.FilterGenre -> stringResource(R.string.search_omnibox_jump_genre, omniboxCmd.genre)
                        else -> ""
                    }
                    Surface(
                        color = colors.primarySubtle,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clickable {
                                when (omniboxCmd) {
                                    is SearchOmniboxCommand.JumpAniListId -> onAnimeCatalogClick?.invoke(omniboxCmd.anilistId)
                                    is SearchOmniboxCommand.FilterGenre -> onExploreGenre?.invoke(omniboxCmd.genre)
                                    is SearchOmniboxCommand.JumpMalId -> scope.launch {
                                        val alId = ExternalIntegrationsRepository.resolveMalIdToAnilistId(omniboxCmd.malId)
                                        if (alId != null) onAnimeCatalogClick?.invoke(alId)
                                    }
                                    else -> Unit
                                }
                            }
                    ) {
                        Text(
                            text = chipLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // 1. Nyaa Parent Category Pill Bar (All 7 root groups)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(parentNyaaCategories, key = { it.code }) { spec ->
                        val isSelected = activeParentCode == spec.code
                        BentoPillChip(
                            label = if (isArabicLocale) spec.shortLabelAr else spec.shortLabelEn,
                            selected = isSelected,
                            onClick = { viewModel.onEvent(SearchUiEvent.SetNyaaCategory(spec.code)) }
                        )
                    }
                }

                // 1b. Contextual Subcategory Pills (All 17 official Nyaa subcategories!)
                AnimatedVisibility(visible = activeSubcategories.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(activeSubcategories, key = { "sub_${it.code}" }) { sub ->
                            val isSubSelected = uiState.nyaaCategoryCode == sub.code
                            FilterChip(
                                selected = isSubSelected,
                                onClick = { viewModel.onEvent(SearchUiEvent.SetNyaaCategory(sub.code)) },
                                label = {
                                    Text(
                                        text = if (isArabicLocale) sub.shortLabelAr else sub.shortLabelEn,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isSubSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primarySubtle,
                                    selectedLabelColor = colors.primary,
                                    containerColor = colors.surfaceVariant.copy(alpha = 0.55f),
                                    labelColor = colors.textSecondary
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                }

                // 2. Trust Mode + Sort + Grouping + Uploader Chips Row
                val defaultUploaders = remember { listOf("SubsPlease", "Erai-raws", "EMBER", "Judas") }
                val popularUploaders = remember(collectionsState.pinnedUploaders) {
                    (collectionsState.pinnedUploaders + defaultUploaders).distinct()
                }
                val activeCustomUploader = uiState.selectedUploaderFilter?.takeIf {
                    it.isNotBlank() && popularUploaders.none { pop -> pop.equals(it, ignoreCase = true) }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.isGroupedView,
                            onClick = { viewModel.onEvent(SearchUiEvent.ToggleGroupedView) },
                            label = {
                                Text(
                                    "Season Batches",
                                    style = AppTypography.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }

                    // Active custom uploader chip if not in defaults + Pinned Uploaders
                    if (activeCustomUploader != null) {
                        item {
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.onEvent(SearchUiEvent.SetUploaderFilter(null)) },
                                label = {
                                    Text("User: $activeCustomUploader ✕", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }

                    // Trust filter chips
                    items(listOf("0" to "All Filters", "1" to "No Remakes", "2" to "Trusted Only")) { (code, label) ->
                        val isSel = uiState.nyaaFilterMode == code
                        FilterChip(
                            selected = isSel,
                            onClick = { viewModel.onEvent(SearchUiEvent.SetNyaaFilterMode(code)) },
                            label = { Text(label, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }

                    // Instant 1-tap quality / format filter chips (client-side, zero extra network call)
                    items(listOf("1080p", "720p", "4K")) { res ->
                        val isResActive = uiState.filterSelection.resolution.equals(res, ignoreCase = true)
                        FilterChip(
                            selected = isResActive,
                            onClick = {
                                val next = if (isResActive) null else res
                                viewModel.onEvent(SearchUiEvent.ApplyFilters(uiState.filterSelection.copy(resolution = next)))
                            },
                            label = { Text(res, fontSize = 11.sp, fontWeight = if (isResActive) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }
                    item {
                        val isHevc = uiState.filterSelection.codec.equals("HEVC", ignoreCase = true)
                        FilterChip(
                            selected = isHevc,
                            onClick = {
                                viewModel.onEvent(SearchUiEvent.ApplyFilters(uiState.filterSelection.copy(codec = if (isHevc) null else "HEVC")))
                            },
                            label = { Text("HEVC", fontSize = 11.sp, fontWeight = if (isHevc) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }
                    item {
                        val isBatch = uiState.filterSelection.isBatchOnly
                        FilterChip(
                            selected = isBatch,
                            onClick = {
                                viewModel.onEvent(SearchUiEvent.ApplyFilters(uiState.filterSelection.copy(isBatchOnly = !isBatch)))
                            },
                            label = { Text("Batch", fontSize = 11.sp, fontWeight = if (isBatch) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }

                    // Sort chips (all Nyaa sort fields supported by NyaaUrlBuilder)
                    items(
                        listOf(
                            SortOption.PublishedDate to "Date",
                            SortOption.Seeders to "Seeders",
                            SortOption.Leechers to "__LEECHERS__",
                            SortOption.Downloads to "Completed",
                            SortOption.Size to "Size"
                        )
                    ) { (option, rawLabel) ->
                        val label = if (rawLabel == "__LEECHERS__") {
                            stringResource(com.aniflow.core.ui.R.string.search_sort_leechers)
                        } else {
                            rawLabel
                        }
                        val isSel = uiState.sortOption == option
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (isSel) {
                                    viewModel.onEvent(SearchUiEvent.ToggleSortDirection)
                                } else {
                                    viewModel.onEvent(SearchUiEvent.SetSortOption(option))
                                }
                            },
                            label = {
                                val dirArrow = if (isSel) {
                                    if (uiState.sortDirection == SortDirection.Descending) " ↓" else " ↑"
                                } else ""
                                Text("$label$dirArrow", fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }

                    // Popular & pinned uploaders
                    items(popularUploaders) { uploaderName ->
                        val isSelected = uiState.selectedUploaderFilter.equals(uploaderName, ignoreCase = true)
                        val isPinned = collectionsState.pinnedUploaders.any { it.equals(uploaderName, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                viewModel.onEvent(
                                    SearchUiEvent.SetUploaderFilter(if (isSelected) null else uploaderName)
                                )
                            },
                            label = { Text(if (isPinned) "★ $uploaderName" else uploaderName, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }
                }

                // 3. Saved Searches Quick Chips when search field is empty
                if (localQuery.isBlank() && collectionsState.savedSearches.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(collectionsState.savedSearches.take(8), key = { "ss_${it.id}" }) { saved ->
                            Surface(
                                color = colors.primarySubtle,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable {
                                    viewModel.runSavedQuery(saved.query, saved.categoryCode, saved.filterMode)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = saved.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Offline banner
                if (uiState.isOffline) {
                    Surface(
                        color = AppSemanticColors.Warning.copy(alpha = 0.1f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppSemanticColors.Warning.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null, tint = AppSemanticColors.Warning, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Offline — showing cached results", style = AppTypography.Caption, color = colors.textSecondary)
                        }
                    }
                }

                // Content: Only show suggestions if actively suggesting with suggestions, otherwise render live results!
                when {
                    uiState.status is SearchStatus.Suggesting && uiState.suggestions.isNotEmpty() -> {
                        SearchSuggestionsView(
                            suggestions = uiState.suggestions,
                            recentHistory = uiState.history,
                            onSelectSuggestion = { viewModel.onEvent(SearchUiEvent.SelectSuggestion(it)) },
                            onDeleteHistoryEntry = { viewModel.onEvent(SearchUiEvent.DeleteHistoryEntry(it)) },
                            onClearAllHistory = { viewModel.onEvent(SearchUiEvent.ClearAllHistory) },
                            onConvertToSavedSearch = { q ->
                                collectionsStore.addSavedSearch(
                                    query = q,
                                    categoryCode = uiState.nyaaCategoryCode,
                                    filterMode = uiState.nyaaFilterMode
                                )
                                Toast.makeText(context, "Saved search: $q", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    (uiState.status is SearchStatus.SearchingLocal || uiState.status is SearchStatus.SearchingProvider) && uiState.results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AniSkeletonList(count = 6)
                        }
                    }
                    uiState.status is SearchStatus.Failed && uiState.results.isEmpty() -> {
                        AniErrorState(
                            title = "Search failed",
                            reason = (uiState.status as SearchStatus.Failed).message,
                            onRetry = { viewModel.onEvent(SearchUiEvent.Retry) },
                            secondaryActionText = "Open Live Nyaa Portal",
                            onSecondaryAction = { onOpenPortal(null) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    uiState.status is SearchStatus.Empty || uiState.results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Text("No results found", style = AppTypography.Title, color = colors.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text("Try different keywords, clear uploader filter, or browse Live Nyaa Web", style = AppTypography.Caption, color = colors.textMuted)
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { onOpenPortal(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Default.Public, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Live Nyaa Portal", fontWeight = FontWeight.Bold, color = colors.onPrimary)
                                }
                            }
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                        ) {
                            // Results list + Select All header + Display Modes + Pagination
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 8.dp,
                                    bottom = bottomDockPadding + (if (uiState.selectedBatchIds.isNotEmpty()) 82.dp else 20.dp)
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                            if (!uiState.isGroupedView) {
                                item(key = "search_multiselect_header") {
                                    val visibleIds = remember(uiState.results) {
                                        uiState.results.filterIsInstance<SearchResultItem.ReleaseResult>().map { it.id }.toSet()
                                    }
                                    val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in uiState.selectedBatchIds }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${uiState.results.size} releases (Page ${uiState.currentPage})",
                                            style = AppTypography.Caption,
                                            color = colors.textMuted
                                        )
                                        Surface(
                                            color = if (allSelected) colors.primarySubtle else colors.surfaceVariant,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.clickable { viewModel.onEvent(SearchUiEvent.SelectAllVisibleForBatch) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Icon(Icons.Default.SelectAll, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = if (allSelected) stringResource(R.string.select_none) else stringResource(R.string.select_all),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (allSelected) colors.primary else colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!uiState.isGroupedView && brokerSettings.feedDisplayMode == FeedDisplayMode.PosterGrid) {
                                val uniqueResults = uiState.results.distinctBy { it.id }
                                val releaseItems = uniqueResults.filterIsInstance<SearchResultItem.ReleaseResult>()
                                val otherItems = uniqueResults.filter { it !is SearchResultItem.ReleaseResult }
                                itemsIndexed(otherItems, key = { idx, item -> "other_${idx}_${item.id}" }) { _, item ->
                                    SearchResultRow(
                                        item = item,
                                        compactMode = false,
                                        onClick = {
                                            when (item) {
                                                is SearchResultItem.GroupedAnimeResult -> viewModel.onEvent(SearchUiEvent.OpenBatchSelectionSheet(item))
                                                is SearchResultItem.AnimeResult -> onAnimeClick(item.id)
                                                else -> Unit
                                            }
                                        }
                                    )
                                }
                                itemsIndexed(
                                    items = releaseItems.chunked(2),
                                    key = { rowIdx, pair -> "grid_${rowIdx}_${pair.joinToString("_") { it.id }}" }
                                ) { _, rowPair ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        rowPair.forEach { rel ->
                                            SearchPosterGridItem(
                                                item = rel,
                                                isSelectedForBatch = uiState.selectedBatchIds.contains(rel.id),
                                                onToggleBatch = {
                                                    viewModel.onEvent(SearchUiEvent.ToggleBatchSelection(rel.id))
                                                    viewModel.onEvent(SearchUiEvent.ToggleCompareSelection(rel.id))
                                                },
                                                onQuickRelay = { directRelayRelease = it },
                                                onClick = { onReleaseClick(rel.id) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowPair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                val uniqueResults = uiState.results.distinctBy { it.id }
                                itemsIndexed(uniqueResults, key = { idx, item -> "list_${idx}_${item.id}" }) { _, item ->
                                    val isBatchSelected = uiState.selectedBatchIds.contains(item.id)
                                    val isCompareSelected = uiState.selectedForCompareIds.contains(item.id)
                                    val isItemStaged = item is SearchResultItem.ReleaseResult && (
                                        stagedReleaseIds.contains(item.id) ||
                                            stagedReleaseIds.contains(item.title.trim().lowercase())
                                        )
                                    val isItemFav = item is SearchResultItem.ReleaseResult &&
                                        collectionsState.favoriteReleases.any { it.releaseId == item.id }
                                    SearchResultRow(
                                        item = item,
                                        isSelectedForCompare = isCompareSelected,
                                        showCompareCheckbox = false,
                                        onToggleCompare = { viewModel.onEvent(SearchUiEvent.ToggleCompareSelection(item.id)) },
                                        isSelectedForBatch = isBatchSelected,
                                        showBatchCheckbox = true,
                                        onToggleBatch = {
                                            viewModel.onEvent(SearchUiEvent.ToggleBatchSelection(item.id))
                                            viewModel.onEvent(SearchUiEvent.ToggleCompareSelection(item.id))
                                        },
                                        onQuickRelay = { rel -> directRelayRelease = rel },
                                        onQuickStage = { rel ->
                                            viewModel.onEvent(SearchUiEvent.BatchQueueDownloads(listOf(rel)))
                                        },
                                        isStaged = isItemStaged,
                                        isFavorite = isItemFav,
                                        onToggleFavorite = { rel ->
                                            val added = collectionsStore.toggleFavoriteRelease(
                                                SavedFavoriteRelease(
                                                    releaseId = rel.id,
                                                    title = rel.title,
                                                    animeTitle = rel.animeTitle?.takeIf { it.isNotBlank() } ?: rel.title,
                                                    uploader = rel.uploader,
                                                    resolution = rel.resolution,
                                                    sizeFormatted = rel.sizeFormatted,
                                                    magnetUrl = rel.magnetUri,
                                                    torrentUrl = TorrentClientBridge.resolveTorrentUrlOrNull(context, rel.torrentUrl)
                                                )
                                            )
                                            Toast.makeText(
                                                context,
                                                if (added) "Added to Favorites" else "Removed from Favorites",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        compactMode = brokerSettings.feedDisplayMode == FeedDisplayMode.CompactList,
                                        onClick = {
                                            when (item) {
                                                is SearchResultItem.GroupedAnimeResult -> viewModel.onEvent(SearchUiEvent.OpenBatchSelectionSheet(item))
                                                is SearchResultItem.AnimeResult -> onAnimeClick(item.id)
                                                is SearchResultItem.ReleaseResult -> onReleaseClick(item.id)
                                                else -> Unit
                                            }
                                        }
                                    )
                                }
                            }

                            if (uiState.hasNextPage) {
                                item(key = "search_load_more") {
                                    OutlinedButton(
                                        onClick = { viewModel.onEvent(SearchUiEvent.LoadMore) },
                                        enabled = uiState.status !is SearchStatus.SearchingProvider,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    ) {
                                        if (uiState.status is SearchStatus.SearchingProvider) {
                                            CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text("Load Page ${uiState.currentPage + 1}", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        // Global Multi-Select Relay & Compare Action Bar (docked cleanly above bottom bar)
                        if (uiState.selectedBatchIds.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth(),
                                color = colors.surfaceElevated,
                                shadowElevation = 6.dp
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    HorizontalDivider(color = colors.primary.copy(alpha = 0.45f), thickness = 1.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            IconButton(
                                                onClick = {
                                                    viewModel.onEvent(SearchUiEvent.ClearBatchSelection)
                                                    viewModel.onEvent(SearchUiEvent.ClearCompareSelection)
                                                },
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.surfaceVariant)
                                            ) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            val selectedTotalBytes = remember(uiState.results, uiState.selectedBatchIds) {
                                                uiState.results
                                                    .filterIsInstance<SearchResultItem.ReleaseResult>()
                                                    .filter { it.id in uiState.selectedBatchIds }
                                                    .sumOf { parseFormattedSizeToBytes(it.sizeFormatted) }
                                            }
                                            val sizeSuffix = if (selectedTotalBytes > 0L) " • ~${formatSearchBatchBytes(selectedTotalBytes)}" else ""
                                            Text(
                                                text = "${uiState.selectedBatchIds.size} selected$sizeSuffix",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (uiState.selectedForCompareIds.size >= 2) {
                                                Surface(
                                                    color = colors.surfaceVariant,
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .height(36.dp)
                                                        .clickable { viewModel.onEvent(SearchUiEvent.OpenCompareSheet) }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 10.dp)
                                                    ) {
                                                        Icon(Icons.Default.CompareArrows, contentDescription = "Compare", tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                                                    }
                                                }
                                            }

                                            Surface(
                                                color = colors.primarySubtle,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .height(36.dp)
                                                    .clickable { viewModel.onEvent(SearchUiEvent.StageSelectedReleases) }
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 12.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(stringResource(R.string.home_action_stage), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                                }
                                            }

                                            Button(
                                                onClick = { showMultiRelayModal = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp),
                                                modifier = Modifier.height(36.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text(stringResource(R.string.home_action_relay), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        // trace.moe Visual Search Results Sheet
        if (showVisualSearchSheet) {
            ModalBottomSheet(
                onDismissRequest = { showVisualSearchSheet = false },
                containerColor = colors.background
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_visual_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    when {
                        isVisualSearching -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 18.dp)) {
                                CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.search_visual_loading), color = colors.textSecondary, fontSize = 12.5.sp)
                            }
                        }
                        visualSearchError != null -> {
                            Text(visualSearchError.orEmpty(), color = colors.error, fontSize = 12.sp)
                        }
                        visualMatches.isEmpty() -> {
                            Text(stringResource(R.string.search_visual_empty), color = colors.textMuted, fontSize = 12.5.sp)
                        }
                        else -> {
                            visualMatches.take(6).forEach { m ->
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        if (!m.previewImageUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(m.previewImageUrl).crossfade(true).build(),
                                                imageLoader = NyaaFlowImageLoader.get(context),
                                                contentDescription = m.displayTitle,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(width = 76.dp, height = 48.dp).clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(m.displayTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "EP ${m.episodeLabel ?: "?"} • ${m.formattedTimestamp} • ${(m.similarity * 100).toInt()}%",
                                                fontSize = 10.5.sp,
                                                color = colors.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (onAnimeCatalogClick != null) {
                                                Surface(
                                                    color = colors.primary,
                                                    shape = RoundedCornerShape(50),
                                                    modifier = Modifier.clickable {
                                                        showVisualSearchSheet = false
                                                        onAnimeCatalogClick(m.anilistId)
                                                    }
                                                ) {
                                                    Text(stringResource(R.string.search_visual_open), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.onPrimary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                                                }
                                            }
                                            Surface(
                                                color = colors.surfaceVariant,
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.clickable {
                                                    showVisualSearchSheet = false
                                                    val q = listOfNotNull(m.displayTitle, m.episodeLabel).joinToString(" ")
                                                    localQuery = q
                                                    viewModel.runSavedQuery(q, "1_2", "0")
                                                }
                                            ) {
                                                Text(stringResource(R.string.search_visual_nyaa), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        // Global Multi-Select Dispatch Modal
        if (showMultiRelayModal) {
            val selectedReleases = uiState.results
                .filterIsInstance<SearchResultItem.ReleaseResult>()
                .filter { it.id in uiState.selectedBatchIds }
            val dispatchItems = selectedReleases.mapNotNull { rel ->
                val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val fallback = cleanId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                    ?.let { "$activeBaseMirror/download/$it.torrent" }
                val uri = rel.magnetUri?.takeIf { it.isNotBlank() }
                    ?: rel.torrentUrl?.takeIf { it.isNotBlank() }
                    ?: fallback
                    ?: return@mapNotNull null
                rel.title to uri
            }
            val torrentFallbacks = selectedReleases.mapNotNull { rel ->
                val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val fallback = cleanId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                    ?.let { "$activeBaseMirror/download/$it.torrent" }
                val url = TorrentClientBridge.resolveTorrentUrlOrNull(context, rel.torrentUrl) ?: fallback ?: return@mapNotNull null
                rel.title to url
            }
            if (dispatchItems.isNotEmpty()) {
                TorrentClientDispatchModal(
                    batchTitle = "Search Selection (${dispatchItems.size})",
                    items = dispatchItems,
                    torrentFallbackItems = torrentFallbacks,
                    onDismiss = { showMultiRelayModal = false }
                )
            } else {
                showMultiRelayModal = false
            }
        }

        // Single Release Direct 1-Tap Relay Modal
        directRelayRelease?.let { rel ->
            val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
            val fallbackTorrent = cleanId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                ?.let { "$activeBaseMirror/download/$it.torrent" }
            val resolvedTorrent = TorrentClientBridge.resolveTorrentUrlOrNull(context, rel.torrentUrl) ?: fallbackTorrent
            val primaryUri = rel.magnetUri?.takeIf { it.isNotBlank() } ?: resolvedTorrent
            if (primaryUri != null) {
                TorrentClientDispatchModal(
                    batchTitle = rel.title,
                    items = listOf(rel.title to primaryUri),
                    torrentFallbackItems = resolvedTorrent?.let { listOf(rel.title to it) } ?: emptyList(),
                    onDismiss = { directRelayRelease = null }
                )
            } else {
                directRelayRelease = null
            }
        }

        // Advanced Filter Builder Modal
        if (uiState.showFilterSheet) {
            AdvancedFilterBuilderSheet(
                initialSelection = uiState.filterSelection,
                onApply = { viewModel.onEvent(SearchUiEvent.ApplyFilters(it)) },
                onSaveAsPreset = { filterSel ->
                    val presetQuery = uiState.query.trim().ifBlank {
                        listOfNotNull(filterSel.resolution, filterSel.codec, filterSel.source, if (filterSel.isBatchOnly) "Batch" else null)
                            .joinToString(" ")
                            .ifBlank { "1080p" }
                    }
                    val filterMode = when {
                        filterSel.isTrustedOnly -> "2"
                        filterSel.excludeRemakes -> "1"
                        else -> uiState.nyaaFilterMode
                    }
                    val presetName = buildString {
                        append(presetQuery)
                        filterSel.resolution?.takeIf { !presetQuery.contains(it, ignoreCase = true) }?.let { append(" • $it") }
                        filterSel.codec?.takeIf { !presetQuery.contains(it, ignoreCase = true) }?.let { append(" • $it") }
                        if (filterSel.isTrustedOnly) append(" • Trusted")
                    }
                    collectionsStore.addSavedSearch(
                        query = presetQuery,
                        categoryCode = uiState.nyaaCategoryCode,
                        filterMode = filterMode,
                        name = presetName
                    )
                    com.aniflow.core.ui.settings.AppActivityLogStore.getInstance(context).record(
                        com.aniflow.core.ui.settings.ActivityCategory.SEARCH,
                        "Saved preset: $presetName",
                        "Category ${uiState.nyaaCategoryCode}"
                    )
                    android.widget.Toast.makeText(context, "Saved filter preset: $presetName", android.widget.Toast.LENGTH_SHORT).show()
                    viewModel.onEvent(SearchUiEvent.SaveAsPreset(filterSel))
                    viewModel.onEvent(SearchUiEvent.SetFilterSheetVisible(false))
                },
                onDismiss = { viewModel.onEvent(SearchUiEvent.SetFilterSheetVisible(false)) }
            )
        }

        // Release Comparison Modal
        if (uiState.showCompareSheet && uiState.comparisonResult != null) {
            ReleaseComparisonSheet(
                comparisonResult = uiState.comparisonResult!!,
                onSelectForDownload = { releaseId ->
                    viewModel.onEvent(SearchUiEvent.CloseCompareSheet)
                    onReleaseClick(releaseId)
                },
                onDismiss = { viewModel.onEvent(SearchUiEvent.CloseCompareSheet) }
            )
        }

        // Batch Selection Modal
        if (uiState.showBatchSelectionSheet && uiState.selectedGroupForBatch != null) {
            EpisodeBatchSelectionSheet(
                groupedAnime = uiState.selectedGroupForBatch!!,
                onQueueBatchDownload = { releases ->
                    viewModel.onEvent(SearchUiEvent.BatchQueueDownloads(releases))
                },
                onDismiss = { viewModel.onEvent(SearchUiEvent.CloseBatchSelectionSheet) }
            )
        }

        // Batch success toast
        uiState.batchSuccessNotification?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    color = AppSemanticColors.Success,
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = msg,
                            style = AppTypography.Caption.copy(fontWeight = FontWeight.Bold),
                            color = InkOnAccent
                        )
                        Spacer(Modifier.width(12.dp))
                        IconButton(
                            onClick = { viewModel.onEvent(SearchUiEvent.DismissBatchSuccessNotification) },
                            modifier = Modifier.size(18.dp)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = "Dismiss", tint = InkOnAccent, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun parseFormattedSizeToBytes(raw: String): Long {
    val clean = raw.trim().replace(",", "")
    if (clean.isEmpty()) return 0L
    val match = Regex("""^([0-9]+(?:\.[0-9]+)?)\s*([KMGT]?i?B)$""", RegexOption.IGNORE_CASE).find(clean) ?: return 0L
    val value = match.groupValues[1].toDoubleOrNull() ?: return 0L
    val unit = match.groupValues[2].uppercase(java.util.Locale.ROOT)
    val multiplier = when (unit) {
        "B" -> 1.0
        "KB", "KIB" -> 1024.0
        "MB", "MIB" -> 1024.0 * 1024.0
        "GB", "GIB" -> 1024.0 * 1024.0 * 1024.0
        "TB", "TIB" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
        else -> return 0L
    }
    return (value * multiplier).toLong().coerceAtLeast(0L)
}

private fun formatSearchBatchBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return if (value >= 100.0 || idx == 0) "${value.toInt()} ${units[idx]}"
    else String.format(java.util.Locale.US, "%.1f %s", value, units[idx])
}

