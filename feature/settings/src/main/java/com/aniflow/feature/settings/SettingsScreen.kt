package com.aniflow.feature.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AniConfirmationDialog
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.components.MalSyncSheet
import com.aniflow.core.ui.components.UpdateAvailableDialog
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.FeedDisplayMode
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.ThemeAccent
import com.aniflow.core.ui.theme.ThemeMode
import com.aniflow.core.ui.util.AnimeArtworkRepository
import com.aniflow.core.ui.util.GitHubReleaseInfo
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UpdateCheckResult
import com.aniflow.domain.enums.NetworkType
import com.aniflow.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val maxConcurrentDownloads: Int = 3,
    val maxSegmentsPerDownload: Int = 4,
    val networkRule: NetworkType = NetworkType.AnyNetwork,
    val downloadDirectory: String = "Download/NyaaFlow",
    val libraryDirectory: String = "Movies/Anime",
    val themeMode: String = "Dark",
    val wifiOnly: Boolean = true,
    val autoPlayNext: Boolean = true,
    val defaultAudioLanguage: String = "Japanese",
    val defaultSubtitleLanguage: String = "English",
    val lowStorageThresholdGb: Int = 5,
    val searchHistoryRetentionDays: Int = 30,
    val nyaaMirror: String = "https://nyaa.si/"
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        observeSettings()
    }

    private fun observeSettings() {
        if (settingsRepository == null) return
        viewModelScope.launch {
            settingsRepository.observeMaxConcurrentDownloads().collect {
                _uiState.value = _uiState.value.copy(maxConcurrentDownloads = it)
            }
        }
        viewModelScope.launch {
            settingsRepository.observeDownloadDirectory().collect {
                _uiState.value = _uiState.value.copy(downloadDirectory = it)
            }
        }
        viewModelScope.launch {
            settingsRepository.observeNyaaMirror().collect {
                _uiState.value = _uiState.value.copy(nyaaMirror = it)
            }
        }
        viewModelScope.launch {
            settingsRepository.observeThemeMode().collect {
                _uiState.value = _uiState.value.copy(themeMode = it)
            }
        }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        viewModelScope.launch {
            settingsRepository?.setMaxConcurrentDownloads(count)
        }
    }

    fun setNyaaMirror(mirror: String) {
        _uiState.value = _uiState.value.copy(nyaaMirror = mirror)
        viewModelScope.launch {
            settingsRepository?.setNyaaMirror(mirror)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(wifiOnly = enabled)
    }

    fun setAutoPlayNext(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoPlayNext = enabled)
    }

    fun setThemeMode(mode: String) {
        _uiState.value = _uiState.value.copy(themeMode = mode)
        viewModelScope.launch {
            settingsRepository?.setThemeMode(mode)
        }
    }
}

/**
 * Hierarchical SettingsScreen wired directly to persisted AppBrokerPreferences & SettingsRepository.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: (() -> Unit)? = null,
    onNavigateToProfiles: () -> Unit = {},
    onNavigateToAutomation: () -> Unit = {},
    onNavigateToStorage: () -> Unit = {},
    onNavigateToDiagnostics: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerState by prefs.state.collectAsState()
    val colors = AniFlowTheme.colors
    val installedClients = remember { TorrentClientBridge.getInstalledTorrentClients(context) }
    val scope = rememberCoroutineScope()

    var aria2Url by remember(brokerState.aria2RpcUrl) { mutableStateOf(brokerState.aria2RpcUrl) }
    var aria2Secret by remember(brokerState.aria2RpcSecret) { mutableStateOf(brokerState.aria2RpcSecret) }
    var qbitUrl by remember(brokerState.qbittorrentUrl) { mutableStateOf(brokerState.qbittorrentUrl) }
    var qbitUser by remember(brokerState.qbittorrentUsername) { mutableStateOf(brokerState.qbittorrentUsername) }
    var qbitPass by remember(brokerState.qbittorrentPassword) { mutableStateOf(brokerState.qbittorrentPassword) }
    var torrServeUrl by remember(brokerState.torrServeUrl) { mutableStateOf(brokerState.torrServeUrl) }
    var remoteMediaBaseUrl by remember(brokerState.remoteMediaBaseUrl) { mutableStateOf(brokerState.remoteMediaBaseUrl) }
    var serverVerifyResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var torrServeVerifyResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showAdvancedServers by remember {
        mutableStateOf(
            brokerState.aria2RpcUrl.isNotBlank() ||
                brokerState.qbittorrentUrl.isNotBlank() ||
                brokerState.torrServeUrl.isNotBlank()
        )
    }
    var showMalSyncSheet by remember { mutableStateOf(false) }
    val animeLibStore = remember { UserAnimeLibraryStore.getInstance(context) }
    val animeLibState by animeLibStore.state.collectAsState()
    var showResetDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var pendingReleaseDialog by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    val pinnedClientName = remember(brokerState.preferredClientPackage, installedClients) {
        if (brokerState.preferredClientPackage.isBlank()) {
            "Ask Every Time"
        } else {
            installedClients.firstOrNull { it.packageName == brokerState.preferredClientPackage }?.displayName
                ?: brokerState.preferredClientPackage
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Settings & Theme Studio", style = AppTypography.Title, color = colors.textPrimary) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back", tint = colors.textPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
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
                bottom = 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
        ) {
            // 1. Theme Studio, Daylight Mode & Feed Style
            item {
                Column {
                    AniSectionHeader(
                        title = "Theme Studio & Display",
                        subtitle = "Customize Daylight/Obsidian mode, accent palette, and anime posters"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Light / Dark / System Segmented Pills
                            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = "Appearance Mode",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(
                                        Triple(ThemeMode.System, "System", Icons.Default.SettingsBrightness),
                                        Triple(ThemeMode.Light, "Daylight", Icons.Default.LightMode),
                                        Triple(ThemeMode.Dark, "Obsidian", Icons.Default.DarkMode)
                                    ).forEach { (mode, label, icon) ->
                                        val isSel = brokerState.themeMode == mode
                                        Surface(
                                            color = if (isSel) colors.primary else colors.surfaceVariant,
                                            shape = RoundedCornerShape(50),
                                            border = if (isSel) null else BorderStroke(1.dp, colors.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    prefs.setThemeMode(mode)
                                                    viewModel.setThemeMode(mode.name)
                                                }
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = if (isSel) colors.onPrimary else colors.textSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = label,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSel) colors.onPrimary else colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Accent Palette Swatch Strip
                            Column {
                                Text(
                                    text = "Color Palette",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(ThemeAccent.entries) { accent ->
                                        val isSel = brokerState.themeAccent == accent
                                        val swatch = if (colors.isDark) accent.darkSwatch else accent.lightSwatch
                                        Surface(
                                            color = if (isSel) colors.primarySubtle else colors.surfaceVariant,
                                            shape = RoundedCornerShape(16.dp),
                                            border = BorderStroke(
                                                width = if (isSel) 1.5.dp else 1.dp,
                                                color = if (isSel) colors.primary else colors.border
                                            ),
                                            modifier = Modifier.clickable { prefs.setThemeAccent(accent) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                ) {
                                                    if (isSel) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = null,
                                                            tint = if (colors.isDark) InkOnAccent else Color.White,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(7.dp))
                                                Text(
                                                    text = accent.displayName,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = colors.textPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Feed Layout Mode Selector
                            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = "Feed Display Layout",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(
                                        Triple(FeedDisplayMode.PosterCards, "Cards", Icons.Default.ViewAgenda),
                                        Triple(FeedDisplayMode.PosterGrid, "Grid", Icons.Default.GridView),
                                        Triple(FeedDisplayMode.CompactList, "Compact", Icons.AutoMirrored.Filled.ViewList)
                                    ).forEach { (mode, label, icon) ->
                                        val isSel = brokerState.feedDisplayMode == mode
                                        Surface(
                                            color = if (isSel) colors.primary else colors.surfaceVariant,
                                            shape = RoundedCornerShape(50),
                                            border = if (isSel) null else BorderStroke(1.dp, colors.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { prefs.setFeedDisplayMode(mode) }
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = if (isSel) colors.onPrimary else colors.textSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = label,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSel) colors.onPrimary else colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            AniSettingRow(
                                title = "Adaptive Mobile Skin on Live Nyaa Web",
                                description = "Sync Daylight/Obsidian & accent palette inside Nyaa WebView",
                                icon = Icons.Default.Palette,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.webPortalDarkCss,
                                        onCheckedChange = { prefs.setWebPortalDarkCss(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )

                            AniSettingRow(
                                title = "Fetch Anime Posters (MyAnimeList)",
                                description = "Load cover artwork, ratings & synopsis via Jikan + Nyaa",
                                icon = Icons.Default.Image,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.fetchAnimeArtwork,
                                        onCheckedChange = { prefs.setFetchAnimeArtwork(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )

                            AniSettingRow(
                                title = "Clear Artwork Cache",
                                description = "Reset cached MyAnimeList poster lookups",
                                currentValue = "Reset",
                                icon = Icons.Default.Palette,
                                onClick = {
                                    AnimeArtworkRepository.clearCache(context)
                                    Toast.makeText(context, "Cleared poster artwork cache", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }

            // 1B. GitHub Releases Update Checker
            item {
                Column {
                    AniSectionHeader(
                        title = "App Updates (GitHub Releases)",
                        subtitle = "Check ahmedabbas358/Nyaa-App for new APK releases"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Auto-Check Updates on Launch",
                                description = "Notify quietly when a newer GitHub Release is published",
                                icon = Icons.Default.SystemUpdate,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.autoCheckUpdates,
                                        onCheckedChange = { prefs.setAutoCheckUpdates(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            AniSettingRow(
                                title = "Check for Updates Now",
                                description = updateStatusText ?: "Installed: v${GitHubUpdateChecker.getInstalledVersionName(context)}",
                                icon = Icons.Default.SystemUpdate,
                                trailingContent = if (isCheckingUpdate) {
                                    {
                                        CircularProgressIndicator(
                                            color = colors.primary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = if (!isCheckingUpdate) {
                                    {
                                        isCheckingUpdate = true
                                        updateStatusText = "Querying GitHub Releases…"
                                        scope.launch {
                                            when (val res = GitHubUpdateChecker.checkForUpdate(context)) {
                                                is UpdateCheckResult.UpdateAvailable -> {
                                                    updateStatusText = "New release ${res.release.tagName} available!"
                                                    pendingReleaseDialog = res.release
                                                }
                                                is UpdateCheckResult.UpToDate -> {
                                                    updateStatusText = "You are up to date (v${res.currentVersion})"
                                                    Toast.makeText(context, "Up to date (v${res.currentVersion})", Toast.LENGTH_SHORT).show()
                                                }
                                                is UpdateCheckResult.Error -> {
                                                    updateStatusText = res.message
                                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            isCheckingUpdate = false
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            // 2. Multi-Download External Relay Broker
            item {
                Column {
                    AniSectionHeader(title = "External Relay Target", subtitle = "Default downloader for single & batch dispatch")
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Pinned Downloader App",
                                description = "${installedClients.size} compatible torrent/download apps detected",
                                currentValue = pinnedClientName,
                                icon = Icons.AutoMirrored.Filled.Launch,
                                onClick = {
                                    val packages = listOf("") + installedClients.map { it.packageName }
                                    val idx = packages.indexOf(brokerState.preferredClientPackage).coerceAtLeast(0)
                                    val nextPkg = packages[(idx + 1) % packages.size]
                                    prefs.setPreferredClientPackage(nextPkg)
                                }
                            )
                            Column(modifier = Modifier.padding(AppSpacing.md)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Parallel .torrent Verify Concurrency", style = AppTypography.BodySmall, color = colors.textPrimary)
                                    Text("${brokerState.maxConcurrentRelays}", style = AppTypography.numericSpeed, color = colors.primary)
                                }
                                Slider(
                                    value = brokerState.maxConcurrentRelays.toFloat(),
                                    onValueChange = {
                                        val count = it.toInt().coerceIn(1, 6)
                                        prefs.setMaxConcurrentRelays(count)
                                        viewModel.setMaxConcurrentDownloads(count)
                                    },
                                    valueRange = 1f..6f,
                                    steps = 4,
                                    colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary)
                                )
                            }

                            // 1DM & Large Batch Tuning Controls
                            AniSettingRow(
                                title = androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_compact_magnets),
                                description = androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_compact_magnets_desc),
                                icon = Icons.Default.Tune,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.compactMagnetsForBatch,
                                        onCheckedChange = { prefs.setCompactMagnetsForBatch(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = 6.dp)
                            ) {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_chunk_size_label),
                                    style = AppTypography.BodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(15, 25, 40, 0).forEach { cap ->
                                        val active = brokerState.batchChunkSize == cap
                                        Surface(
                                            color = if (active) colors.primary else colors.surfaceVariant,
                                            shape = AppShapes.pill,
                                            border = if (active) null else BorderStroke(1.dp, colors.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { prefs.setBatchChunkSize(cap) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                                Text(
                                                    text = if (cap == 0) androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_chunk_all) else "$cap",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (active) colors.onPrimary else colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column(modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = 8.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Auto-Next Return Delay", style = AppTypography.BodySmall, color = colors.textPrimary)
                                    Text("${brokerState.autoNextDelayMs} ms", style = AppTypography.numericSpeed, color = colors.primary)
                                }
                                Slider(
                                    value = brokerState.autoNextDelayMs.toFloat(),
                                    onValueChange = { prefs.setAutoNextDelayMs((it / 50f).toLong() * 50L) },
                                    valueRange = 300f..2000f,
                                    colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary)
                                )
                            }

                            val oneDmPkg = installedClients.firstOrNull { TorrentClientBridge.is1dmPackage(it.packageName) }?.packageName
                            if (oneDmPkg != null) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppSpacing.md, vertical = 10.dp)
                                ) {
                                    Button(
                                        onClick = { TorrentClientBridge.trigger1dmStartAll(context, oneDmPkg) },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.success.copy(alpha = 0.16f), contentColor = colors.success),
                                        shape = AppShapes.pill,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_1dm_start_all),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    Button(
                                        onClick = { TorrentClientBridge.trigger1dmPauseAll(context, oneDmPkg) },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.warning.copy(alpha = 0.16f), contentColor = colors.warning),
                                        shape = AppShapes.pill,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(com.aniflow.core.ui.R.string.relay_1dm_pause_all),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Nyaa Provider & Mirror Domain
            item {
                Column {
                    AniSectionHeader(
                        title = "Nyaa Provider & Mirrors",
                        subtitle = "Active mirror & Anti-Censorship DNS-over-HTTPS"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Active Nyaa Mirror",
                                description = "Tap to cycle through official and mirror domains",
                                currentValue = when (brokerState.nyaaMirrorUrl) {
                                    "https://nyaa.si/" -> "nyaa.si (Official)"
                                    "https://nyaa.land/" -> "nyaa.land (Mirror)"
                                    "https://nyaa.net/" -> "nyaa.net (Alt)"
                                    "https://nyaa.iss.one/" -> "nyaa.iss.one (Proxy)"
                                    else -> brokerState.nyaaMirrorUrl
                                },
                                icon = Icons.Default.Public,
                                onClick = {
                                    val nextMirror = when (brokerState.nyaaMirrorUrl) {
                                        "https://nyaa.si/" -> "https://nyaa.land/"
                                        "https://nyaa.land/" -> "https://nyaa.net/"
                                        "https://nyaa.net/" -> "https://nyaa.iss.one/"
                                        else -> "https://nyaa.si/"
                                    }
                                    prefs.setNyaaMirror(nextMirror)
                                    viewModel.setNyaaMirror(nextMirror)
                                }
                            )
                            AniSettingRow(
                                title = "Wi-Fi Only Background Sync",
                                description = "Restrict background Nyaa polling to unmetered Wi-Fi",
                                icon = Icons.Default.Wifi,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.wifiOnlySync,
                                        onCheckedChange = {
                                            prefs.setWifiOnlySync(it)
                                            viewModel.setWifiOnly(it)
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            AniSettingRow(
                                title = "Anti-Censorship DNS (DoH)",
                                description = "Cloudflare & Google DoH active automatically",
                                currentValue = "Active",
                                icon = Icons.Default.PrivacyTip
                            )
                        }
                    }
                }
            }

            // 4. Remote Relay Servers (Optional — collapsed by default unless configured)
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.settings_remote_servers_title),
                        subtitle = stringResource(R.string.settings_remote_servers_subtitle)
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showAdvancedServers = !showAdvancedServers }
                                    .padding(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Dns, contentDescription = null, tint = colors.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Aria2 / qBittorrent / TorrServe",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            fontSize = 13.5.sp
                                        )
                                        Text(
                                            text = if (brokerState.aria2RpcUrl.isNotBlank() || brokerState.qbittorrentUrl.isNotBlank() || brokerState.torrServeUrl.isNotBlank()) {
                                                "Configured"
                                            } else {
                                                "Optional — tap to configure"
                                            },
                                            fontSize = 11.sp,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (showAdvancedServers) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.textMuted
                                )
                            }

                            AnimatedVisibility(visible = showAdvancedServers) {
                                Column(
                                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val fieldColors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.primary,
                                        unfocusedBorderColor = colors.border,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Dns, contentDescription = null, tint = colors.primary)
                                        Spacer(Modifier.padding(horizontal = 4.dp))
                                        Text("Aria2 JSON-RPC", fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 14.sp)
                                    }
                                    OutlinedTextField(
                                        value = aria2Url,
                                        onValueChange = { aria2Url = it },
                                        label = { Text("RPC Endpoint (e.g. http://192.168.1.50:6800/jsonrpc)") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = aria2Secret,
                                        onValueChange = { aria2Secret = it },
                                        label = { Text("RPC Secret Token (Optional)") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Spacer(Modifier.height(6.dp))
                                    Text("qBittorrent WebUI v2", fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 14.sp)
                                    OutlinedTextField(
                                        value = qbitUrl,
                                        onValueChange = { qbitUrl = it },
                                        label = { Text("WebUI Base URL (e.g. http://192.168.1.50:8080)") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = qbitUser,
                                            onValueChange = { qbitUser = it },
                                            label = { Text("Username") },
                                            singleLine = true,
                                            colors = fieldColors,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = qbitPass,
                                            onValueChange = { qbitPass = it },
                                            label = { Text("Password") },
                                            singleLine = true,
                                            colors = fieldColors,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.primary)
                                        Spacer(Modifier.padding(horizontal = 4.dp))
                                        Text(stringResource(R.string.torrserve_settings_label), fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 14.sp)
                                    }
                                    OutlinedTextField(
                                        value = torrServeUrl,
                                        onValueChange = { torrServeUrl = it },
                                        label = { Text(stringResource(R.string.torrserve_settings_hint)) },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = remoteMediaBaseUrl,
                                        onValueChange = { remoteMediaBaseUrl = it },
                                        label = { Text(stringResource(R.string.remote_media_url_label)) },
                                        placeholder = { Text(stringResource(R.string.remote_media_url_hint)) },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    AniSettingRow(
                                        title = stringResource(R.string.qbit_sequential_default),
                                        description = stringResource(R.string.qbit_sequential_default_desc),
                                        icon = Icons.Default.Dns,
                                        trailingContent = {
                                            Switch(
                                                checked = brokerState.qbitSequentialByDefault,
                                                onCheckedChange = { prefs.setQbitSequentialByDefault(it) },
                                                colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                            )
                                        }
                                    )
                                    AniSettingRow(
                                        title = stringResource(R.string.player_auto_mark_watched),
                                        description = stringResource(R.string.player_auto_mark_watched_desc),
                                        icon = Icons.Default.PlayArrow,
                                        trailingContent = {
                                            Switch(
                                                checked = brokerState.autoMarkWatchedOnComplete,
                                                onCheckedChange = { prefs.setAutoMarkWatchedOnComplete(it) },
                                                colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                            )
                                        }
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = {
                                                prefs.setAria2Config(aria2Url, aria2Secret)
                                                prefs.setQbittorrentConfig(qbitUrl, qbitUser, qbitPass)
                                                prefs.setTorrServeUrl(torrServeUrl)
                                                prefs.setRemoteMediaBaseUrl(remoteMediaBaseUrl)
                                                Toast.makeText(context, "Saved server & streaming settings", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            shape = AppShapes.pill,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Save Servers", fontWeight = FontWeight.Bold, color = colors.onPrimary)
                                        }

                                        Button(
                                            onClick = {
                                                prefs.setAria2Config(aria2Url, aria2Secret)
                                                prefs.setQbittorrentConfig(qbitUrl, qbitUser, qbitPass)
                                                prefs.setTorrServeUrl(torrServeUrl)
                                                prefs.setRemoteMediaBaseUrl(remoteMediaBaseUrl)
                                                scope.launch {
                                                    val snapshot = prefs.current
                                                    val results = mutableListOf<Pair<Boolean, String>>()
                                                    if (snapshot.aria2RpcUrl.isNotBlank()) {
                                                        results.add(RemoteServerRelay.testAria2Connection(snapshot.aria2RpcUrl, snapshot.aria2RpcSecret))
                                                    }
                                                    if (snapshot.qbittorrentUrl.isNotBlank()) {
                                                        results.add(RemoteServerRelay.testQbittorrentConnection(snapshot))
                                                    }
                                                    if (snapshot.torrServeUrl.isNotBlank()) {
                                                        val ts = RemoteServerRelay.testTorrServeConnection(snapshot.torrServeUrl)
                                                        torrServeVerifyResult = ts
                                                        results.add(ts)
                                                    }
                                                    val summary = if (results.isEmpty()) {
                                                        false to "Enter Aria2, qBittorrent, or TorrServe URL first"
                                                    } else {
                                                        val allOk = results.all { it.first }
                                                        allOk to results.joinToString(" • ") { it.second }
                                                    }
                                                    serverVerifyResult = summary
                                                    Toast.makeText(context, summary.second, Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primarySubtle, contentColor = colors.primary),
                                            shape = AppShapes.pill,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Verify URL", fontWeight = FontWeight.Bold, color = colors.primary)
                                        }
                                    }

                                    serverVerifyResult?.let { (ok, msg) ->
                                        Text(
                                            text = msg,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (ok) colors.success else colors.error
                                        )
                                    }
                                    torrServeVerifyResult?.let { (ok, msg) ->
                                        if (serverVerifyResult?.second?.contains(msg) != true) {
                                            Text(
                                                text = "TorrServe: $msg",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (ok) colors.success else colors.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4.5 MyAnimeList Integration (Direct Username & XML first; OAuth2 optional)
            item {
                val dirtyCount = remember(animeLibState.entries) {
                    animeLibState.entries.values.count { it.malDirty && (it.malId ?: 0) > 0 }
                }
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.mal_settings_title),
                        subtitle = stringResource(R.string.mal_settings_subtitle)
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AniSettingRow(
                                title = stringResource(R.string.mal_sync_title),
                                description = when {
                                    brokerState.isMalOAuthConnected -> {
                                        stringResource(R.string.mal_connected_as, brokerState.malUsername.ifBlank { "MAL" }) +
                                            if (dirtyCount > 0) " • $dirtyCount pending" else ""
                                    }
                                    brokerState.malUsername.isNotBlank() -> {
                                        stringResource(R.string.mal_direct_connected_as, brokerState.malUsername)
                                    }
                                    else -> {
                                        stringResource(R.string.mal_not_connected)
                                    }
                                },
                                icon = Icons.Default.Sync,
                                onClick = { showMalSyncSheet = true }
                            )
                            AniSettingRow(
                                title = stringResource(R.string.mal_auto_sync),
                                description = stringResource(R.string.mal_auto_sync_desc),
                                icon = Icons.Default.AutoMode,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.malAutoSync,
                                        onCheckedChange = { prefs.setMalAutoSync(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            OutlinedButton(
                                onClick = { showMalSyncSheet = true },
                                shape = AppShapes.pill,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.mal_sync_title), fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                            AniSettingRow(
                                title = stringResource(R.string.mal_confirm_before_sync),
                                description = stringResource(R.string.mal_confirm_before_sync_desc),
                                icon = Icons.Default.AutoMode,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.confirmBeforeMalSync,
                                        onCheckedChange = { prefs.setConfirmBeforeMalSync(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 4.6 Release Matching & Player Defaults
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.settings_match_policy_title),
                        subtitle = "Confidence threshold, remake filtering & audio/subtitle preferences"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(stringResource(R.string.settings_min_confidence), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("EXACT_MATCH" to "Exact", "HIGH_CONFIDENCE" to "High", "POSSIBLE_MATCH" to "Possible").forEach { (key, label) ->
                                    val active = brokerState.minReleaseMatchConfidence == key
                                    Surface(
                                        color = if (active) colors.primary else colors.surfaceVariant,
                                        shape = AppShapes.pill,
                                        modifier = Modifier.clickable { prefs.setMinReleaseMatchConfidence(key) }
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) colors.onPrimary else colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                            AniSettingRow(
                                title = stringResource(R.string.settings_hide_remakes),
                                description = "Filter out Nyaa releases flagged as remake",
                                icon = Icons.Default.Tune,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.nyaaHideRemakes,
                                        onCheckedChange = { prefs.setNyaaHideRemakes(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            Text(stringResource(R.string.settings_preferred_audio), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ja" to "Japanese", "en" to "English", "ar" to "Arabic").forEach { (code, label) ->
                                    val active = brokerState.preferredAudioLanguage == code
                                    Surface(
                                        color = if (active) colors.primary else colors.surfaceVariant,
                                        shape = AppShapes.pill,
                                        modifier = Modifier.clickable { prefs.setPreferredAudioLanguage(code) }
                                    ) {
                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) colors.onPrimary else colors.textSecondary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                }
                            }
                            Text(stringResource(R.string.settings_preferred_sub), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ar" to "Arabic", "en" to "English", "ja" to "Japanese").forEach { (code, label) ->
                                    val active = brokerState.preferredSubtitleLanguage == code
                                    Surface(
                                        color = if (active) colors.primary else colors.surfaceVariant,
                                        shape = AppShapes.pill,
                                        modifier = Modifier.clickable { prefs.setPreferredSubtitleLanguage(code) }
                                    ) {
                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) colors.onPrimary else colors.textSecondary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4.65 Comfort & Smart Integrations (AniSkip, Clipboard Detector, Filler Filter Default)
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.settings_comfort_title),
                        subtitle = stringResource(R.string.settings_comfort_subtitle)
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = stringResource(R.string.settings_auto_skip_title),
                                description = stringResource(R.string.settings_auto_skip_desc),
                                icon = Icons.Default.Tune,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.autoSkipIntroOutro,
                                        onCheckedChange = { prefs.setAutoSkipIntroOutro(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            AniSettingRow(
                                title = stringResource(R.string.settings_clipboard_title),
                                description = stringResource(R.string.settings_clipboard_desc),
                                icon = Icons.Default.Palette,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.clipboardLinkDetectorEnabled,
                                        onCheckedChange = { prefs.setClipboardLinkDetectorEnabled(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            AniSettingRow(
                                title = stringResource(R.string.settings_hide_fillers_title),
                                description = stringResource(R.string.settings_hide_fillers_desc),
                                icon = Icons.Default.Tune,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.hideFillerEpisodesDefault,
                                        onCheckedChange = { prefs.setHideFillerEpisodesDefault(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                            AniSettingRow(
                                title = stringResource(R.string.settings_privacy_title),
                                description = stringResource(R.string.settings_privacy_desc),
                                icon = Icons.Default.Tune,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.privacyIncognitoMode,
                                        onCheckedChange = { prefs.setPrivacyIncognitoMode(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 4.66 AniList OAuth2 & Dual-Sync, Transmission RPC, and Real-Debrid (BYOK)
            item {
                var anilistClientInput by remember(brokerState.anilistClientId) { mutableStateOf(brokerState.anilistClientId) }
                var anilistTokenInput by remember { mutableStateOf("") }
                var anilistStatusMsg by remember { mutableStateOf<String?>(null) }
                var txUrlInput by remember(brokerState.transmissionUrl) { mutableStateOf(brokerState.transmissionUrl) }
                var txUserInput by remember(brokerState.transmissionUsername) { mutableStateOf(brokerState.transmissionUsername) }
                var txPassInput by remember(brokerState.transmissionPassword) { mutableStateOf(brokerState.transmissionPassword) }
                var txStatusMsg by remember { mutableStateOf<String?>(null) }
                var rdKeyInput by remember(brokerState.realDebridApiKey) { mutableStateOf(brokerState.realDebridApiKey) }
                var rdStatusMsg by remember { mutableStateOf<String?>(null) }
                var tbKeyInput by remember(brokerState.torBoxApiKey) { mutableStateOf(brokerState.torBoxApiKey) }
                var tbStatusMsg by remember { mutableStateOf<String?>(null) }

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // AniList OAuth2 & Dual-Sync Card
                    Column {
                        AniSectionHeader(
                            title = stringResource(R.string.settings_anilist_title),
                            subtitle = if (brokerState.isAniListConnected) {
                                "Connected: ${brokerState.anilistUsername.ifBlank { "AniList User" }}"
                            } else {
                                stringResource(R.string.settings_anilist_subtitle)
                            }
                        )
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, if (brokerState.isAniListConnected) colors.success.copy(alpha = 0.55f) else colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = anilistClientInput,
                                    onValueChange = { anilistClientInput = it },
                                    label = { Text(stringResource(R.string.settings_anilist_client_id), fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val res = com.aniflow.core.ui.anime.AniListIntegrationRepository.launchOAuthLogin(context, anilistClientInput)
                                        res.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.settings_anilist_oauth_btn), fontWeight = FontWeight.Bold)
                                }
                                OutlinedTextField(
                                    value = anilistTokenInput,
                                    onValueChange = { anilistTokenInput = it },
                                    label = { Text(stringResource(R.string.settings_anilist_token_hint), fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val res = com.aniflow.core.ui.anime.AniListIntegrationRepository.connectWithPersonalToken(context, anilistTokenInput)
                                                anilistStatusMsg = res.fold(
                                                    onSuccess = { name -> anilistTokenInput = ""; "Connected as $name" },
                                                    onFailure = { err -> err.message ?: "Failed" }
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(stringResource(R.string.settings_anilist_connect_token), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    if (brokerState.isAniListConnected) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = com.aniflow.core.ui.anime.AniListIntegrationRepository.pullUserList(context)
                                                    anilistStatusMsg = res.fold(
                                                        onSuccess = { "Pulled $it AniList entries" },
                                                        onFailure = { it.message ?: "Pull failed" }
                                                    )
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text(stringResource(R.string.settings_anilist_pull), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                                if (brokerState.isAniListConnected) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = com.aniflow.core.ui.anime.AniListIntegrationRepository.pushAllTrackedEntries(context)
                                                    anilistStatusMsg = res.fold(
                                                        onSuccess = { "Pushed $it entries to AniList" },
                                                        onFailure = { it.message ?: "Push failed" }
                                                    )
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text(stringResource(R.string.settings_anilist_push), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        OutlinedButton(
                                            onClick = {
                                                prefs.disconnectAniList()
                                                anilistStatusMsg = "Disconnected"
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text(stringResource(R.string.settings_anilist_disconnect), fontSize = 11.sp, color = colors.error, fontWeight = FontWeight.Bold) }
                                    }
                                }
                                AniSettingRow(
                                    title = stringResource(R.string.settings_anilist_auto_sync),
                                    description = "Keep AniList synced whenever you update episodes",
                                    icon = Icons.Default.Tune,
                                    trailingContent = {
                                        Switch(
                                            checked = brokerState.anilistAutoSync,
                                            onCheckedChange = { prefs.setAniListConfig(anilistClientInput, it) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                        )
                                    }
                                )
                                anilistStatusMsg?.let {
                                    Text(it, fontSize = 11.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Transmission RPC Card
                    Column {
                        AniSectionHeader(
                            title = stringResource(R.string.settings_transmission_title),
                            subtitle = stringResource(R.string.settings_transmission_subtitle)
                        )
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = txUrlInput,
                                    onValueChange = { txUrlInput = it },
                                    label = { Text("http://192.168.1.50:9091", fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = txUserInput,
                                        onValueChange = { txUserInput = it },
                                        label = { Text("Username", fontSize = 11.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = txPassInput,
                                        onValueChange = { txPassInput = it },
                                        label = { Text("Password", fontSize = 11.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            prefs.setTransmissionConfig(txUrlInput, txUserInput, txPassInput)
                                            Toast.makeText(context, "Transmission saved", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                                    OutlinedButton(
                                        onClick = {
                                            prefs.setTransmissionConfig(txUrlInput, txUserInput, txPassInput)
                                            scope.launch {
                                                val (_, msg) = RemoteServerRelay.testTransmissionConnection(prefs.current)
                                                txStatusMsg = msg
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Test RPC", fontWeight = FontWeight.Bold) }
                                }
                                txStatusMsg?.let {
                                    Text(it, fontSize = 11.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Real-Debrid (BYOK) Card
                    Column {
                        AniSectionHeader(
                            title = stringResource(R.string.settings_rd_title),
                            subtitle = stringResource(R.string.settings_rd_subtitle)
                        )
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, if (brokerState.isRealDebridConfigured) colors.success.copy(alpha = 0.5f) else colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = rdKeyInput,
                                    onValueChange = { rdKeyInput = it },
                                    label = { Text(stringResource(R.string.settings_rd_key_hint), fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            prefs.setRealDebridApiKey(rdKeyInput)
                                            Toast.makeText(context, "Real-Debrid key saved securely", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                                    OutlinedButton(
                                        onClick = {
                                            prefs.setRealDebridApiKey(rdKeyInput)
                                            scope.launch {
                                                val (_, msg) = com.aniflow.core.ui.anime.ExternalIntegrationsRepository.testRealDebridConnection(rdKeyInput)
                                                rdStatusMsg = msg
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Test Key", fontWeight = FontWeight.Bold) }
                                }
                                rdStatusMsg?.let {
                                    Text(it, fontSize = 11.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // TorBox (BYOK) Card
                    Column {
                        AniSectionHeader(
                            title = stringResource(R.string.settings_torbox_title),
                            subtitle = stringResource(R.string.settings_torbox_subtitle)
                        )
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, if (brokerState.isTorBoxConfigured) colors.success.copy(alpha = 0.5f) else colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = tbKeyInput,
                                    onValueChange = { tbKeyInput = it },
                                    label = { Text(stringResource(R.string.settings_torbox_key_hint), fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            prefs.setTorBoxApiKey(tbKeyInput)
                                            Toast.makeText(context, "TorBox key saved securely", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                                    OutlinedButton(
                                        onClick = {
                                            prefs.setTorBoxApiKey(tbKeyInput)
                                            scope.launch {
                                                val (_, msg) = com.aniflow.core.ui.anime.ExternalIntegrationsRepository.testTorBoxConnection(tbKeyInput)
                                                tbStatusMsg = msg
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Test Key", fontWeight = FontWeight.Bold) }
                                }
                                tbStatusMsg?.let {
                                    Text(it, fontSize = 11.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // 4.7 Security & Legal Compliance
            item {
                Column {
                    AniSectionHeader(
                        title = stringResource(R.string.settings_security_legal_title),
                        subtitle = stringResource(R.string.settings_security_legal_subtitle)
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_vault_keystore_ok),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.success
                            )
                            Text(
                                text = stringResource(R.string.settings_legal_notice),
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                            OutlinedButton(
                                onClick = {
                                    prefs.wipeAllCredentials()
                                    Toast.makeText(context, "Cleared encrypted tokens & server passwords", Toast.LENGTH_SHORT).show()
                                },
                                shape = AppShapes.pill,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.settings_wipe_credentials), fontWeight = FontWeight.Bold, color = colors.error)
                            }
                        }
                    }
                }
            }

            // 5. Subsystems & Info
            item {
                Column {
                    AniSectionHeader(title = "Subsystems & Diagnostics", subtitle = "Profiles, automation, and NyaaFlow info")
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Quality Profiles",
                                description = "Resolution, codec, and language preferences",
                                icon = Icons.Default.Tune,
                                onClick = onNavigateToProfiles
                            )
                            AniSettingRow(
                                title = "Automation Rules",
                                description = "Conditional triggers for staging Nyaa updates",
                                icon = Icons.Default.AutoMode,
                                onClick = onNavigateToAutomation
                            )
                            AniSettingRow(
                                title = "Storage Locations",
                                description = "Export & .torrent download paths",
                                icon = Icons.Default.Storage,
                                onClick = onNavigateToStorage
                            )
                            AniSettingRow(
                                title = "System Diagnostics",
                                description = "Provider health and network checks",
                                icon = Icons.Default.Healing,
                                onClick = onNavigateToDiagnostics
                            )
                            AniSettingRow(
                                title = "About & Developer (Ahmed Abbas)",
                                description = "Version ${GitHubUpdateChecker.getInstalledVersionName(context)} • GitHub, LinkedIn & Updates",
                                icon = Icons.Default.Info,
                                onClick = onNavigateToAbout
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMalSyncSheet) {
        MalSyncSheet(onDismiss = { showMalSyncSheet = false })
    }

    pendingReleaseDialog?.let { rel ->
        UpdateAvailableDialog(
            release = rel,
            currentVersion = GitHubUpdateChecker.getInstalledVersionName(context),
            onDismiss = { pendingReleaseDialog = null },
            onIgnoreVersion = {
                prefs.setDismissedUpdateTag(rel.tagName)
                pendingReleaseDialog = null
            }
        )
    }

    if (showResetDialog) {
        AniConfirmationDialog(
            title = "Reset Settings?",
            message = "Restores default broker and mirror settings.",
            confirmText = "Reset",
            isDestructive = true,
            onConfirm = { showResetDialog = false },
            onDismiss = { showResetDialog = false }
        )
    }
}
