package com.aniflow.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography

enum class NotificationCategory(val label: String) {
    All("All"),
    Downloads("Downloads"),
    Anime("Portal & Search"),
    Automation("Relays"),
    System("System")
}

data class AniNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val timestampFormatted: String,
    val category: NotificationCategory,
    val isRead: Boolean = false,
    val deepLinkRoute: String? = null
)

/**
 * NotificationsScreen — Real categorized alerts backed by persisted [AppActivityLogStore].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit = {},
    onNavigateRoute: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activityStore = remember { AppActivityLogStore.getInstance(context) }
    val activityEntries by activityStore.state.collectAsState()

    var selectedCategoryIndex by remember { mutableIntStateOf(0) }
    val categories = NotificationCategory.entries.toTypedArray()

    val notifications = remember(activityEntries) {
        activityEntries.map { entry ->
            val category = when (entry.category) {
                ActivityCategory.DOWNLOAD -> NotificationCategory.Downloads
                ActivityCategory.RELAY -> NotificationCategory.Automation
                ActivityCategory.PORTAL, ActivityCategory.SEARCH -> NotificationCategory.Anime
                ActivityCategory.SYSTEM -> NotificationCategory.System
            }
            AniNotificationItem(
                id = entry.id,
                title = entry.title,
                message = entry.subtitle,
                timestampFormatted = DateUtils.getRelativeTimeSpanString(
                    entry.timestampMs,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                ).toString(),
                category = category,
                isRead = entry.isRead,
                deepLinkRoute = entry.route
            )
        }
    }

    val activeCategory = categories[selectedCategoryIndex]
    val filteredNotifications = if (activeCategory == NotificationCategory.All) {
        notifications
    } else {
        notifications.filter { it.category == activeCategory }
    }
    val unreadCount = notifications.count { !it.isRead }
    val colors = AniFlowTheme.colors

    Scaffold(
        topBar = {
            AniAppBar(
                title = "Notifications",
                subtitle = if (unreadCount > 0) "$unreadCount unread alert(s)" else "All caught up",
                onBack = onBack,
                actions = {
                    if (notifications.isNotEmpty()) {
                        IconButton(onClick = { activityStore.markAllRead() }) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Mark all as read",
                                tint = colors.primary
                            )
                        }
                        IconButton(onClick = { activityStore.clearAll() }) {
                            Icon(
                                imageVector = Icons.Default.ClearAll,
                                contentDescription = "Clear all notifications",
                                tint = colors.textMuted
                            )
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
                selectedTabIndex = selectedCategoryIndex,
                containerColor = colors.surface,
                contentColor = colors.textPrimary,
                edgePadding = AppSpacing.md,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedCategoryIndex]),
                        color = colors.primary
                    )
                }
            ) {
                categories.forEachIndexed { index, cat ->
                    Tab(
                        selected = selectedCategoryIndex == index,
                        onClick = { selectedCategoryIndex = index },
                        text = {
                            Text(
                                text = cat.label,
                                style = AppTypography.Subtitle.copy(
                                    fontWeight = if (selectedCategoryIndex == index) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selectedCategoryIndex == index) colors.primary else colors.textSecondary
                            )
                        }
                    )
                }
            }

            if (filteredNotifications.isEmpty()) {
                AniEmptyState(
                    title = "No notifications",
                    description = "When relays complete, images save, or mirror checks run, alerts will appear here.",
                    icon = Icons.Default.NotificationsNone,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredNotifications, key = { it.id }) { item ->
                        NotificationCard(
                            item = item,
                            onClick = {
                                activityStore.markRead(item.id)
                                item.deepLinkRoute?.let { onNavigateRoute(it) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: AniNotificationItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val categoryIcon = when (item.category) {
        NotificationCategory.Downloads -> Icons.Default.Download
        NotificationCategory.Anime -> Icons.Default.Public
        NotificationCategory.Automation -> Icons.Default.AutoAwesome
        NotificationCategory.System -> Icons.Default.Settings
        NotificationCategory.All -> Icons.Default.Notifications
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (item.isRead) colors.surface else colors.surfaceElevated
        ),
        shape = AppShapes.medium,
        border = BorderStroke(
            1.dp,
            if (!item.isRead) colors.primary.copy(alpha = 0.5f) else colors.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(AppSpacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primarySubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.title,
                        style = AppTypography.Subtitle.copy(
                            fontWeight = if (!item.isRead) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = item.timestampFormatted,
                        style = AppTypography.Caption,
                        color = colors.textMuted
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = item.message,
                    style = AppTypography.BodySmall,
                    color = if (item.isRead) colors.textMuted else colors.textSecondary
                )
            }

            if (!item.isRead) {
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .align(Alignment.CenterVertically)
                )
            }
        }
    }
}
