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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.components.BentoPastelCard
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkBackground
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.SoftOrchid
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.TextSecondary
import com.aniflow.core.ui.theme.VibrantLavender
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val brokerSettings by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val installedClientsCount = remember { TorrentClientBridge.getInstalledTorrentClients(context).size }
    val activeMirrorHost = remember(brokerSettings.nyaaMirrorUrl) {
        runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull() ?: "nyaa.si"
    }
    val bottomDockPadding = LocalBottomBarPadding.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "More",
                        style = AppTypography.LargeTitle,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground,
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
            // Live Broker Environment Status Strip
            item {
                Surface(
                    color = DarkSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, DarkCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Public, contentDescription = null, tint = AcidLime, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Mirror: $activeMirrorHost",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }
                        Surface(color = SoftLavender.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                            Text(
                                text = "$installedClientsCount client${if (installedClientsCount == 1) "" else "s"} ready",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftLavender,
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
                        containerColor = VibrantLavender,
                        icon = Icons.Default.Public,
                        onClick = onNavigateToPortal,
                        modifier = Modifier.weight(1f)
                    )
                    BentoPastelCard(
                        title = "Batch Paste",
                        subtitle = "Magnets & Nyaa URLs",
                        metricBadge = "IMPORT",
                        containerColor = SoftOrchid,
                        icon = Icons.Default.PlaylistAdd,
                        onClick = onNavigateToImport,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Group 1: Discovery & Relay
            item {
                Column {
                    AniSectionHeader(
                        title = "Discovery & Relay",
                        subtitle = "External download routing, saved queries, and bookmarks"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = AppShapes.medium,
                        border = BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Relay Hub",
                                description = "Inspect staged links, .torrents, and Aria2/qBittorrent dispatches",
                                icon = Icons.Default.Launch,
                                onClick = onNavigateToRelay
                            )
                            AniSettingRow(
                                title = "Favorites",
                                description = "Bookmarked anime, release groups, and uploaders",
                                icon = Icons.Default.Favorite,
                                onClick = onNavigateToFavorites
                            )
                            AniSettingRow(
                                title = "Saved Searches",
                                description = "Monitored Nyaa queries and quick filters",
                                icon = Icons.Default.BookmarkBorder,
                                onClick = onNavigateToSavedSearches
                            )
                            AniSettingRow(
                                title = "Notifications",
                                description = "Release drop and sync alerts",
                                icon = Icons.Default.Notifications,
                                onClick = onNavigateToNotifications
                            )
                        }
                    }
                }
            }

            // Group 2: Automation & Preferences
            item {
                Column {
                    AniSectionHeader(
                        title = "Automation & Profiles",
                        subtitle = "Release scoring rules, quality profiles, and activity"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = AppShapes.medium,
                        border = BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Quality Profiles",
                                description = "Resolution, codec, and audio preference sets",
                                icon = Icons.Default.Tune,
                                onClick = onNavigateToProfiles
                            )
                            AniSettingRow(
                                title = "Automation Dashboard",
                                description = "Live sync intervals and safety limits",
                                icon = Icons.Default.AutoMode,
                                onClick = onNavigateToAutomation
                            )
                            AniSettingRow(
                                title = "Automation Rules",
                                description = "Conditional triggers for staging Nyaa releases",
                                icon = Icons.Default.Rule,
                                onClick = onNavigateToRules
                            )
                            AniSettingRow(
                                title = "Activity History",
                                description = "Search and relay execution logs",
                                icon = Icons.Default.History,
                                onClick = onNavigateToHistory
                            )
                            AniSettingRow(
                                title = "Torrent Export Folders",
                                description = "Output directories for verified .torrent and .txt exports",
                                icon = Icons.Default.Storage,
                                onClick = onNavigateToStorage
                            )
                        }
                    }
                }
            }

            // Group 3: System & Support
            item {
                Column {
                    AniSectionHeader(
                        title = "System & Support",
                        subtitle = "Servers, mirror settings, diagnostics, and build details"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = AppShapes.medium,
                        border = BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Settings & Remote Servers",
                                description = "Theme, Nyaa mirrors, Aria2 RPC, and qBittorrent WebUI",
                                icon = Icons.Default.Settings,
                                onClick = onNavigateToSettings
                            )
                            AniSettingRow(
                                title = "System Diagnostics",
                                description = "Provider health checks across mirrors and network",
                                icon = Icons.Default.Healing,
                                onClick = onNavigateToDiagnostics
                            )
                            AniSettingRow(
                                title = "About NyaaFlow",
                                description = "Version 2.2.0 — Multi-Download Relay Broker",
                                icon = Icons.Default.Info,
                                onClick = onNavigateToAbout
                            )
                        }
                    }
                }
            }
        }
    }
}
