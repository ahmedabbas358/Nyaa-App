package com.aniflow.feature.favorites

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.AnimePosterImage
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.settings.SavedFavoriteRelease
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FavoriteAnimeItem(
    val id: String,
    val title: String,
    val totalEpisodes: Int = 0,
    val downloadedEpisodes: Int = 0
)

data class PreferredUploaderItem(
    val id: String,
    val name: String,
    val scoreBonus: Int = 10
)

data class PreferredGroupItem(
    val id: String,
    val name: String,
    val scoreBonus: Int = 15
)

data class FavoritesUiState(
    val favoriteAnime: List<FavoriteAnimeItem> = emptyList(),
    val preferredUploaders: List<PreferredUploaderItem> = emptyList(),
    val preferredGroups: List<PreferredGroupItem> = emptyList(),
    val isLoading: Boolean = false
)

class FavoritesViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    fun removeFavoriteAnime(id: String) {
        _uiState.value = _uiState.value.copy(
            favoriteAnime = _uiState.value.favoriteAnime.filterNot { it.id == id }
        )
    }

    fun removePreferredUploader(id: String) {
        _uiState.value = _uiState.value.copy(
            preferredUploaders = _uiState.value.preferredUploaders.filterNot { it.id == id }
        )
    }

    fun removePreferredGroup(id: String) {
        _uiState.value = _uiState.value.copy(
            preferredGroups = _uiState.value.preferredGroups.filterNot { it.id == id }
        )
    }
}

/**
 * FavoritesScreen wired live to UserCollectionsStore:
 * - Shows real persisted favorite releases/anime with HD cached posters & 1-tap Relay
 * - Shows real pinned uploaders/groups (tap to filter all releases in Search!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel = remember { FavoritesViewModel() },
    onItemClick: (String) -> Unit = {},
    onOpenRelease: (String) -> Unit = {},
    onSearchUploader: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { UserCollectionsStore.getInstance(context) }
    val storeState by store.state.collectAsState()
    val vmState by viewModel.uiState.collectAsState()
    val colors = AniFlowTheme.colors

    var selectedTab by remember { mutableIntStateOf(0) }
    var relayTarget by remember { mutableStateOf<SavedFavoriteRelease?>(null) }

    val favoriteReleases = storeState.favoriteReleases
    val pinnedUploaders = remember(storeState.pinnedUploaders, vmState.preferredUploaders) {
        (storeState.pinnedUploaders + vmState.preferredUploaders.map { it.name }).distinct()
    }
    val tabs = listOf(
        "Favorites (${favoriteReleases.size})",
        "Uploaders (${pinnedUploaders.size})",
        "Groups (${vmState.preferredGroups.size})"
    )

    Scaffold(
        topBar = {
            AniAppBar(
                title = "Favorites & Uploaders",
                subtitle = "Bookmarked releases & pinned sub groups",
                onBack = onBack
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.surface,
                contentColor = colors.primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = colors.primary
                    )
                }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                style = AppTypography.body.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = if (selectedTab == index) colors.primary else colors.textMuted,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    if (favoriteReleases.isEmpty()) {
                        AniEmptyState(
                            title = "No favorites yet",
                            description = "Tap the heart icon on any Release Inspector screen to bookmark it here for quick access & 1-tap Relay.",
                            icon = Icons.Default.StarBorder,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(favoriteReleases, key = { it.releaseId }) { fav ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (fav.releaseId.isNotBlank()) onOpenRelease(fav.releaseId)
                                            else onItemClick(fav.animeTitle)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        AnimePosterImage(
                                            rawTitle = fav.animeTitle.ifBlank { fav.title },
                                            cornerRadius = 12.dp,
                                            showScoreBadge = false,
                                            modifier = Modifier
                                                .width(56.dp)
                                                .aspectRatio(2f / 3f)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fav.title,
                                                fontSize = 13.sp,
                                                lineHeight = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "${fav.uploader} • ${fav.resolution} • ${fav.sizeFormatted}",
                                                fontSize = 11.sp,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!fav.magnetUrl.isNullOrBlank() || !fav.torrentUrl.isNullOrBlank()) {
                                                Spacer(Modifier.height(6.dp))
                                                Surface(
                                                    color = colors.primarySubtle,
                                                    shape = RoundedCornerShape(50),
                                                    modifier = Modifier.clickable { relayTarget = fav }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    ) {
                                                        Icon(Icons.Default.Launch, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Relay", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                                    }
                                                }
                                            }
                                        }
                                        IconButton(onClick = { store.removeFavoriteRelease(fav.releaseId) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = colors.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (pinnedUploaders.isEmpty()) {
                        AniEmptyState(
                            title = "No pinned uploaders",
                            description = "Tap '+ Pin' next to any uploader in Release Details to jump straight to their releases anytime.",
                            icon = Icons.Default.Person,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            items(pinnedUploaders, key = { "up_$it" }) { uploaderName ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    shape = AppShapes.medium,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSearchUploader(uploaderName) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(AppSpacing.md)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                                            Column {
                                                Text(uploaderName, style = AppTypography.title, color = colors.textPrimary)
                                                Text("Tap to browse all releases →", style = AppTypography.caption, color = colors.primary)
                                            }
                                        }
                                        IconButton(onClick = { store.togglePinnedUploader(uploaderName) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Unpin", tint = colors.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (vmState.preferredGroups.isEmpty()) {
                        AniEmptyState(
                            title = "No preferred release groups",
                            description = "Pin favorite sub groups from Release Details (they appear in Uploaders) or manage Profiles.",
                            icon = Icons.Default.Group,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            items(vmState.preferredGroups, key = { it.id }) { group ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    shape = AppShapes.medium,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSearchUploader(group.name) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(AppSpacing.md)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                                            Column {
                                                Text(group.name, style = AppTypography.title, color = colors.textPrimary)
                                                Text("Selection bonus +${group.scoreBonus}", style = AppTypography.caption, color = colors.success)
                                            }
                                        }
                                        IconButton(onClick = { viewModel.removePreferredGroup(group.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = colors.textMuted)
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

    relayTarget?.let { fav ->
        val link = fav.magnetUrl?.takeIf { it.isNotBlank() } ?: fav.torrentUrl
        if (!link.isNullOrBlank()) {
            TorrentClientDispatchModal(
                batchTitle = fav.title,
                items = listOf(fav.title to link),
                torrentFallbackItems = fav.torrentUrl?.let { listOf(fav.title to it) } ?: emptyList(),
                onDismiss = { relayTarget = null }
            )
        } else {
            relayTarget = null
        }
    }
}
