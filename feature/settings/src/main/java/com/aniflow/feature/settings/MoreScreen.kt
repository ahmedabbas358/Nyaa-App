package com.aniflow.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.aniflow.core.ui.R
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.components.BentoPastelCard
import com.aniflow.core.ui.components.DeveloperAvatarImage
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.theme.ThemeMode
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.util.TorrentClientBridge

/**
 * MoreScreen (Section 12, 146).
 * Central hub for secondary destinations, structured into 4 clean editorial groups:
 * 1. Media & Personal (Favorites, Collections, Watchlist, Saved Searches, Notifications)
 * 2. Intelligence & Automation (Automation, Rules, Rule History, Profiles, History)
 * 3. Storage & Infrastructure (Storage Manager, Storage Setup, Duplicates, Unidentified, Upgrades)
 * 4. System & Support (Settings, Diagnostics, About)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    onNavigateToFavorites: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToCollections: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToWatchlist: () -> Unit = {},
    onNavigateToSavedSearches: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToAutomation: () -> Unit = {},
    onNavigateToRules: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToRuleHistory: () -> Unit = {},
    onNavigateToProfiles: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToStorage: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToStorageSetup: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToDuplicates: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToUnidentifiedMedia: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToUpgrades: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToDiagnostics: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToPortal: () -> Unit = {},
    onNavigateToImport: () -> Unit = {},
    onNavigateToRelay: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToPlayer: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToMyAnime: () -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val collectionsStore = remember { UserCollectionsStore.getInstance(context) }
    val collectionsState by collectionsStore.state.collectAsState()
    val libStore = remember { com.aniflow.core.ui.anime.UserAnimeLibraryStore.getInstance(context) }
    val libState by libStore.state.collectAsState()
    val libStats = remember(libState.entries, libState.watchEvents) { libState.statsSummary() }
    val colors = AniFlowTheme.colors
    val installedClientsCount = remember { TorrentClientBridge.getInstalledTorrentClients(context).size }
    val activeMirrorHost = remember(brokerSettings.nyaaMirrorUrl) {
        runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull() ?: "nyaa.si"
    }
    val bottomDockPadding = LocalBottomBarPadding.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AniScreenHeader(
                title = stringResource(R.string.more_title),
                actions = {
                    IconButton(
                        onClick = {
                            prefs.setThemeMode(if (colors.isDark) ThemeMode.Light else ThemeMode.Dark)
                        }
                    ) {
                        Icon(
                            imageVector = if (colors.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle Daylight / Obsidian Mode",
                            tint = colors.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = colors.textPrimary, modifier = Modifier.size(21.dp))
                    }
                }
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.sm,
                bottom = bottomDockPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Profile & Stats Hero Banner
            item {
                Surface(
                    color = colors.heroSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToProfile)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = libState.profile.displayName,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.heroOnSurface
                            )
                            Text(
                                text = "${libStats.totalTracked} anime • ${libStats.totalEpisodesWatched} ep • ${libStats.currentStreakDays}d streak",
                                fontSize = 11.5.sp,
                                color = colors.heroOnSurface.copy(alpha = 0.80f)
                            )
                        }
                        Surface(
                            color = colors.heroOnSurface.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = stringResource(R.string.profile_stats_title),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.heroOnSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Quick Tools Row (Video Player + Nyaa Search + My Anime + Calendar)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).clickable(onClick = onNavigateToMyAnime)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_my_anime),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary
                                )
                            }
                        }
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).clickable(onClick = onNavigateToCalendar)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_calendar),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).clickable(onClick = onNavigateToPlayer)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_play_video),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).clickable(onClick = onNavigateToSearch)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_search),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }
            }

            // Live Broker Environment Status Strip
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Public, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Mirror: $activeMirrorHost",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Surface(color = colors.primarySubtle, shape = RoundedCornerShape(50)) {
                            Text(
                                text = "$installedClientsCount client${if (installedClientsCount == 1) "" else "s"} ready",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Bento Broker Quick Cards
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BentoPastelCard(
                        title = "Live Nyaa Portal",
                        subtitle = "Cookies & multi-select",
                        metricBadge = "WEB",
                        containerColor = colors.pastelCardA,
                        contentColor = colors.onPastelCardA,
                        icon = Icons.Default.Public,
                        onClick = onNavigateToPortal,
                        modifier = Modifier.weight(1f)
                    )
                    BentoPastelCard(
                        title = "Batch Paste",
                        subtitle = "Magnets & Nyaa URLs",
                        metricBadge = "IMPORT",
                        containerColor = colors.pastelCardB,
                        contentColor = colors.onPastelCardB,
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        onClick = onNavigateToImport,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Group 1: Library & Relay
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.more_group_library),
                        subtitle = "Favorites, pinned uploaders, saved queries, and export routing"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = AppShapes.medium,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Relay Hub",
                                description = "Staged links, verified .torrents, and Aria2/qBittorrent dispatch",
                                currentValue = "$installedClientsCount app${if (installedClientsCount == 1) "" else "s"}",
                                icon = Icons.AutoMirrored.Filled.Launch,
                                onClick = onNavigateToRelay
                            )
                            AniSettingRow(
                                title = "Favorites & Uploaders",
                                description = "Bookmarked releases and pinned sub groups",
                                currentValue = "${collectionsState.favoriteReleases.size} • ${collectionsState.pinnedUploaders.size}",
                                icon = Icons.Default.Favorite,
                                onClick = onNavigateToFavorites
                            )
                            AniSettingRow(
                                title = "Saved Searches",
                                description = "Re-run monitored Nyaa queries & trust filters in 1 tap",
                                currentValue = "${collectionsState.savedSearches.size}",
                                icon = Icons.Default.BookmarkBorder,
                                onClick = onNavigateToSavedSearches
                            )
                            AniSettingRow(
                                title = "Export Folders & Storage",
                                description = "Locations for .torrent, .txt, and .zip batch packs",
                                icon = Icons.Default.Storage,
                                onClick = onNavigateToStorage
                            )
                            AniSettingRow(
                                title = "Activity History",
                                description = "Recent search and relay execution logs",
                                icon = Icons.Default.History,
                                onClick = onNavigateToHistory
                            )
                        }
                    }
                }
            }

            // Group 2: Appearance, Servers & System
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.more_group_system),
                        subtitle = "Themes, remote servers, mirror health, and updates"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = AppShapes.medium,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Theme Studio & Servers",
                                description = "Daylight/Obsidian, 5 accents, Aria2 RPC & qBittorrent",
                                icon = Icons.Default.Settings,
                                onClick = onNavigateToSettings
                            )
                            AniSettingRow(
                                title = "Automation Dashboard",
                                description = "Live sync intervals, safety limits, and alert triggers",
                                icon = Icons.Default.AutoMode,
                                onClick = onNavigateToAutomation
                            )
                            AniSettingRow(
                                title = "Quality Profiles",
                                description = "Preferred resolution, codec, and audio defaults",
                                icon = Icons.Default.Tune,
                                onClick = onNavigateToProfiles
                            )
                            AniSettingRow(
                                title = "System Diagnostics",
                                description = "Mirror latency checks and network health",
                                icon = Icons.Default.Healing,
                                onClick = onNavigateToDiagnostics
                            )
                            AniSettingRow(
                                title = "About & Developer",
                                description = "Version ${GitHubUpdateChecker.getInstalledVersionName(context)} — Ahmed Abbas & GitHub Updates",
                                icon = Icons.Default.Info,
                                onClick = onNavigateToAbout
                            )
                        }
                    }
                }
            }

            // Compact Developer Spotlight Card
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToAbout)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        DeveloperAvatarImage(
                            avatarUrl = GitHubUpdateChecker.DEVELOPER_AVATAR_URL,
                            initials = "AA",
                            modifier = Modifier.size(46.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = GitHubUpdateChecker.DEVELOPER_NAME,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = GitHubUpdateChecker.DEVELOPER_ROLE,
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        Surface(
                            color = colors.primarySubtle,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable {
                                GitHubUpdateChecker.openExternalUrl(context, GitHubUpdateChecker.GITHUB_PROFILE_URL)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = "GitHub",
                                tint = colors.primary,
                                modifier = Modifier.padding(8.dp).size(16.dp)
                            )
                        }
                        Surface(
                            color = colors.primarySubtle,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable {
                                GitHubUpdateChecker.openExternalUrl(context, GitHubUpdateChecker.LINKEDIN_URL)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Work,
                                contentDescription = "LinkedIn",
                                tint = colors.primary,
                                modifier = Modifier.padding(8.dp).size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
