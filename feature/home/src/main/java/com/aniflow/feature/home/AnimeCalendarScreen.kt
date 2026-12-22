package com.aniflow.feature.home

import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.anime.AiringScheduleEntry
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.components.PlatformErrorBanner
import com.aniflow.core.ui.components.formatAiringCountdown
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Weekly Airing Calendar Screen (Section 11):
 * Real schedule fetched from AniList `airingSchedules` across the next 7 days,
 * with countdown timers, Following-Only toggle, and 1-tap per-anime episode notification bell.
 */
@Composable
fun AnimeCalendarScreen(
    onAnimeClick: (Int) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()

    val today = remember { LocalDate.now() }
    val days = remember(today) { (0..6).map { today.plusDays(it.toLong()) } }
    var selectedDayOffset by remember { mutableIntStateOf(0) }
    var followingOnly by remember { mutableStateOf(false) }

    var entries by remember { mutableStateOf<List<AiringScheduleEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val loadDaySchedule: (Int) -> Unit = { offset ->
        scope.launch {
            isLoading = true
            errorMessage = null
            val day = days[offset]
            val zone = ZoneId.systemDefault()
            val fromSec = day.atStartOfDay(zone).toEpochSecond()
            val toSec = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
            val res = AnimeCatalogRepository.fetchAiringSchedule(fromSec, toSec)
            if (res.isSuccess) {
                entries = res.getOrNull().orEmpty()
            } else {
                errorMessage = res.exceptionOrNull()?.message ?: "Failed to load schedule"
            }
            isLoading = false
        }
    }

    LaunchedEffect(selectedDayOffset) {
        loadDaySchedule(selectedDayOffset)
    }

    val followedIds = libState.followedAiringIds
    val filtered = remember(entries, followingOnly, followedIds) {
        if (followingOnly) entries.filter { it.anime.anilistId in followedIds }
        else entries
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val zone = remember { ZoneId.systemDefault() }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = colors.background,
        topBar = {
            AniScreenHeader(
                title = stringResource(R.string.calendar_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { loadDaySchedule(selectedDayOffset) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.primary)
                    }
                },
                bottomContent = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !followingOnly,
                                onClick = { followingOnly = false },
                                label = { Text(stringResource(R.string.calendar_all_shows), fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                shape = RoundedCornerShape(50)
                            )
                            FilterChip(
                                selected = followingOnly,
                                onClick = { followingOnly = true },
                                label = { Text(stringResource(R.string.calendar_following_only), fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                shape = RoundedCornerShape(50)
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(days.indices.toList(), key = { it }) { idx ->
                                val d = days[idx]
                                val active = selectedDayOffset == idx
                                Surface(
                                    color = if (active) colors.primary else colors.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = if (active) null else BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.clickable { selectedDayOffset = idx }
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) colors.onPrimary else colors.textMuted
                                        )
                                        Text(
                                            text = "${d.dayOfMonth}",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (active) colors.onPrimary else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = colors.primary)
                }
            } else if (errorMessage != null && entries.isEmpty()) {
                PlatformErrorBanner(
                    message = errorMessage!!,
                    onRetry = { loadDaySchedule(selectedDayOffset) },
                    modifier = Modifier.padding(top = 14.dp)
                )
            } else if (filtered.isEmpty()) {
                AniEmptyState(
                    title = stringResource(R.string.calendar_empty_day),
                    description = if (followingOnly) "Tap the bell icon on airing shows to get notified." else "Try another day above.",
                    icon = Icons.Default.CalendarToday
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    items(filtered, key = { it.scheduleId }) { entry ->
                        val isFollowed = entry.anime.anilistId in followedIds
                        val airTimeStr = remember(entry.airingAtEpochSec) {
                            Instant.ofEpochSecond(entry.airingAtEpochSec).atZone(zone).format(timeFormatter)
                        }
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (isFollowed) colors.primary.copy(alpha = 0.6f) else colors.border),
                            modifier = Modifier.fillMaxWidth().clickable { onAnimeClick(entry.anime.anilistId) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(entry.anime.coverUrl).crossfade(true).build(),
                                    imageLoader = NyaaFlowImageLoader.get(context),
                                    contentDescription = entry.anime.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(54.dp)
                                        .height(76.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceVariant)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.anime.displayTitle,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.calendar_ep_label, entry.episode) + " • $airTimeStr",
                                        fontSize = 11.sp,
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = formatAiringCountdown(entry.airingAtEpochSec),
                                        fontSize = 10.sp,
                                        color = colors.textMuted
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val nowOn = store.toggleNotifyEpisodes(entry.anime)
                                        val msg = if (nowOn) "Notifications enabled" else "Notifications muted"
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                        contentDescription = "Notify",
                                        tint = if (isFollowed) colors.primary else colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
