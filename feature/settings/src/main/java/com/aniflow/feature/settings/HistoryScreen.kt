package com.aniflow.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography

enum class HistoryTab(val label: String, val icon: ImageVector, val category: ActivityCategory?) {
    All("All", Icons.Default.Download, null),
    Relays("Relays", Icons.AutoMirrored.Filled.Launch, ActivityCategory.RELAY),
    Downloads("Downloads", Icons.Default.Download, ActivityCategory.DOWNLOAD),
    Search("Search", Icons.Default.Search, ActivityCategory.SEARCH),
    Portal("Portal", Icons.Default.Public, ActivityCategory.PORTAL),
    System("System", Icons.Default.Settings, ActivityCategory.SYSTEM)
}

data class UnifiedHistoryItemUiModel(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestampFormatted: String,
    val tab: HistoryTab,
    val entityDestination: String? = null
)

/**
 * HistoryScreen — Live multi-tab activity center backed by persisted [AppActivityLogStore]
 * and [UserCollectionsStore] (zero mock records).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit = {},
    onNavigateDestination: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activityStore = remember { AppActivityLogStore.getInstance(context) }
    val activityEntries by activityStore.state.collectAsState()
    val collections by remember { UserCollectionsStore.getInstance(context) }.state.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = HistoryTab.entries.toTypedArray()
    val activeTab = tabs[selectedTabIndex]

    val tabItems = remember(activityEntries, collections, activeTab) {
        val logItems = activityEntries
            .filter { activeTab.category == null || it.category == activeTab.category }
            .map { entry ->
                val tab = when (entry.category) {
                    ActivityCategory.RELAY -> HistoryTab.Relays
                    ActivityCategory.DOWNLOAD -> HistoryTab.Downloads
                    ActivityCategory.SEARCH -> HistoryTab.Search
                    ActivityCategory.PORTAL -> HistoryTab.Portal
                    ActivityCategory.SYSTEM -> HistoryTab.System
                }
                val relTime = DateUtils.getRelativeTimeSpanString(
                    entry.timestampMs,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                ).toString()
                UnifiedHistoryItemUiModel(
                    id = entry.id,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    timestampFormatted = relTime,
                    tab = tab,
                    entityDestination = entry.route
                )
            }
        val savedSearchItems = if (activeTab == HistoryTab.Search || activeTab == HistoryTab.All) {
            collections.savedSearches.map { s ->
                UnifiedHistoryItemUiModel(
                    id = "saved_${s.id}",
                    title = "Saved: ${s.name}",
                    subtitle = "Query: ${s.query} • Category ${s.categoryCode}",
                    timestampFormatted = DateUtils.getRelativeTimeSpanString(
                        s.createdAtMs,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS
                    ).toString(),
                    tab = HistoryTab.Search
                )
            }
        } else emptyList()

        (logItems + savedSearchItems).distinctBy { it.id }
    }
    val colors = AniFlowTheme.colors

    Scaffold(
        topBar = {
            AniAppBar(
                title = "Activity History",
                subtitle = "${tabItems.size} recorded event(s)",
                onBack = onBack,
                actions = {
                    if (activityEntries.isNotEmpty()) {
                        IconButton(onClick = {
                            val cat = activeTab.category
                            if (cat != null) activityStore.clearCategory(cat) else activityStore.clearAll()
                        }) {
                            Icon(Icons.Default.ClearAll, contentDescription = "Clear history", tint = colors.textMuted)
                        }
                    }
                }
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = colors.surface,
                contentColor = colors.textPrimary,
                edgePadding = AppSpacing.md,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = colors.primary
                    )
                }
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selectedTabIndex == index) colors.primary else colors.textMuted
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = tab.label,
                                    style = AppTypography.Subtitle.copy(
                                        fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selectedTabIndex == index) colors.primary else colors.textSecondary
                                )
                            }
                        }
                    )
                }
            }

            if (tabItems.isEmpty()) {
                AniEmptyState(
                    title = "No ${activeTab.label.lowercase()} history",
                    description = "Searches, batch relays, saved images, portal opens, and system checks will be recorded here automatically.",
                    icon = activeTab.icon,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    items(tabItems, key = { it.id }) { item ->
                        HistoryCard(
                            item = item,
                            onClick = {
                                item.entityDestination?.let { onNavigateDestination(it) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: UnifiedHistoryItemUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.small,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = item.entityDestination != null, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = item.tab.icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = AppTypography.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.subtitle,
                        style = AppTypography.Caption,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.timestampFormatted,
                    style = AppTypography.Caption,
                    color = colors.textMuted
                )
                if (item.entityDestination != null) {
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open item",
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
