package com.aniflow.feature.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.UnifiedBackupManager
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.ShareableCardGenerator
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Profile, Watch Statistics, Achievements, Streaks, Activity & Backup Screen (Sections 12, 14, 17).
 * Honest local-first persistence with JSON Export/Restore & clear Cloud Sync status notice.
 */
@Composable
fun ProfileStatsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()
    val stats = remember(libState.entries, libState.watchEvents) { libState.statsSummary() }
    val isArabic = remember { Locale.getDefault().language == "ar" }
    val scope = rememberCoroutineScope()

    var showEditDialog by remember { mutableStateOf(false) }
    var isSharingCard by remember { mutableStateOf(false) }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (raw.isNullOrBlank()) {
                Toast.makeText(context, "Could not read backup file", Toast.LENGTH_SHORT).show()
            } else {
                val res = UnifiedBackupManager.importFullBackupJson(context, raw)
                val msg = res.getOrElse { "Invalid backup JSON" }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            AniAppBar(
                title = stringResource(R.string.profile_stats_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.profile_edit_title), tint = colors.primary)
                    }
                }
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // 1. Profile Identity Card
            item(key = "profile_card") {
                Surface(
                    color = colors.heroSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        ) {
                            Text(
                                text = libState.profile.displayName.take(2).uppercase(),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(libState.profile.displayName, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.heroOnSurface)
                            Text(libState.profile.handle, fontSize = 11.5.sp, color = colors.heroOnSurface.copy(alpha = 0.78f))
                            if (libState.profile.bio.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(libState.profile.bio, fontSize = 11.5.sp, color = colors.heroOnSurface.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            }

            // 2. KPI Stats Grid
            item(key = "stats_kpis") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile(stringResource(R.string.profile_episodes_watched), "${stats.totalEpisodesWatched}", Modifier.weight(1f))
                    StatTile(stringResource(R.string.profile_hours_watched), String.format(Locale.US, "%.1f", stats.totalHoursWatched), Modifier.weight(1f))
                    StatTile(stringResource(R.string.profile_completed), "${stats.completedCount}", Modifier.weight(1f))
                    StatTile(stringResource(R.string.profile_streak), "${stats.currentStreakDays}", Modifier.weight(1f))
                }
            }

            // 3. Honest Cloud Sync & Backup Card
            item(key = "backup_cloud") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.profile_cloud_notice),
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val json = UnifiedBackupManager.exportFullBackupJson(context)
                                    ExternalLinkDispatcher.shareTextSafely(context, "NyaaFlow_Unified_Backup.json", json)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.profile_unified_backup_export), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/*")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.profile_unified_backup_import), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            enabled = !isSharingCard,
                            onClick = {
                                isSharingCard = true
                                scope.launch {
                                    val posters = (libState.favoriteEntries + libState.allEntriesSorted
                                        .sortedByDescending { it.personalScore ?: (it.averageScore ?: 0) / 10 })
                                        .mapNotNull { it.coverUrl }
                                        .distinct()
                                        .take(9)
                                    val res = ShareableCardGenerator.generateAndShareStatsCard(
                                        context = context,
                                        displayName = libState.profile.displayName,
                                        totalAnime = stats.totalTracked,
                                        totalEpisodes = stats.totalEpisodesWatched,
                                        hoursWatched = stats.totalHoursWatched,
                                        streakDays = stats.currentStreakDays,
                                        topGenres = stats.topGenres.map { it.genre },
                                        posterUrls = posters
                                    )
                                    isSharingCard = false
                                    res.onFailure {
                                        Toast.makeText(context, it.message ?: "Failed to generate card", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (isSharingCard) R.string.profile_share_3x3_busy else R.string.profile_share_3x3),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Top Genres Bar Chart
            if (stats.topGenres.isNotEmpty()) {
                item(key = "top_genres") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                            Text(stringResource(R.string.profile_top_genres), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                            stats.topGenres.forEach { g ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(g.genre, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                        Text("${g.animeCount} (${g.sharePercent.toInt()}%)", fontSize = 10.5.sp, color = colors.textMuted)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (g.sharePercent / 100f).coerceIn(0f, 1f) },
                                        color = colors.primary,
                                        trackColor = colors.surfaceVariant,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Achievements Grid
            item(key = "achievements_hdr") {
                Text(
                    text = "${stringResource(R.string.profile_achievements)} (${stats.achievements.count { it.unlocked }}/${stats.achievements.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
            }
            items(stats.achievements, key = { it.id }) { badge ->
                Surface(
                    color = if (badge.unlocked) colors.primarySubtle else colors.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (badge.unlocked) colors.primary else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = if (badge.unlocked) colors.primary else colors.textMuted,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                            Text(if (isArabic) badge.titleAr else badge.titleEn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(if (isArabic) badge.descriptionAr else badge.descriptionEn, fontSize = 10.5.sp, color = colors.textSecondary)
                            LinearProgressIndicator(
                                progress = { badge.fraction },
                                color = if (badge.unlocked) colors.success else colors.primary,
                                trackColor = colors.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                            )
                        }
                        Text("${badge.progressCurrent}/${badge.progressTarget}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (badge.unlocked) colors.success else colors.textMuted)
                    }
                }
            }

            // 6. Recent Activity Feed
            if (libState.watchEvents.isNotEmpty()) {
                item(key = "activity_hdr") {
                    Text(stringResource(R.string.profile_recent_activity), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                }
                items(libState.watchEvents.take(15), key = { "${it.anilistId}_${it.episodeNumber}_${it.timestampMs}" }) { ev ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text("${ev.animeTitle} • EP ${ev.episodeNumber}", fontSize = 11.5.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Text("+${ev.durationMinutes}m", fontSize = 10.5.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(libState.profile.displayName) }
        var handle by remember { mutableStateOf(libState.profile.handle) }
        var bio by remember { mutableStateOf(libState.profile.bio) }
        var isPrivate by remember { mutableStateOf(libState.profile.isPrivate) }
        var notifyEps by remember { mutableStateOf(libState.profile.notifyNewEpisodesEnabled) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.profile_edit_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("Handle") }, singleLine = true)
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Private Library", color = colors.textPrimary, fontSize = 12.5.sp)
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("New Episode Alerts", color = colors.textPrimary, fontSize = 12.5.sp)
                        Switch(checked = notifyEps, onCheckedChange = { notifyEps = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    store.updateProfile(
                        libState.profile.copy(
                            displayName = name.ifBlank { "Otaku Explorer" },
                            handle = handle.ifBlank { "@nyaaflow_user" },
                            bio = bio,
                            isPrivate = isPrivate,
                            notifyNewEpisodesEnabled = notifyEps
                        )
                    )
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)) {
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
            Text(label, fontSize = 9.5.sp, color = colors.textMuted, maxLines = 1)
        }
    }
}
