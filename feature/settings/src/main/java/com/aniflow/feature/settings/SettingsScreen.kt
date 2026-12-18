package com.aniflow.feature.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniflow.core.ui.components.AniConfirmationDialog
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkBackground
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.PrimaryIndigo
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.ThemeMode
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.TorrentClientBridge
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
    val installedClients = remember { TorrentClientBridge.getInstalledTorrentClients(context) }
    val scope = rememberCoroutineScope()

    var aria2Url by remember(brokerState.aria2RpcUrl) { mutableStateOf(brokerState.aria2RpcUrl) }
    var aria2Secret by remember(brokerState.aria2RpcSecret) { mutableStateOf(brokerState.aria2RpcSecret) }
    var qbitUrl by remember(brokerState.qbittorrentUrl) { mutableStateOf(brokerState.qbittorrentUrl) }
    var qbitUser by remember(brokerState.qbittorrentUsername) { mutableStateOf(brokerState.qbittorrentUsername) }
    var qbitPass by remember(brokerState.qbittorrentPassword) { mutableStateOf(brokerState.qbittorrentPassword) }
    var serverVerifyResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }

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
                title = { Text("Settings", style = AppTypography.Title, color = TextPrimary) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Navigate back", tint = TextPrimary)
                        }
                    }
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
                bottom = 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
        ) {
            // 1. Appearance & Web Portal
            item {
                Column {
                    AniSectionHeader(title = "Appearance & Live Portal", subtitle = "Obsidian Bento palette and embedded WebView")
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Theme Mode",
                                description = "Switch Dark Obsidian, Clean Light, or System",
                                currentValue = brokerState.themeMode.name,
                                icon = Icons.Default.Palette,
                                onClick = {
                                    val next = when (brokerState.themeMode) {
                                        ThemeMode.Dark -> ThemeMode.Light
                                        ThemeMode.Light -> ThemeMode.System
                                        ThemeMode.System -> ThemeMode.Dark
                                    }
                                    prefs.setThemeMode(next)
                                    viewModel.setThemeMode(next.name)
                                }
                            )
                            AniSettingRow(
                                title = "Obsidian Skin on Live Nyaa Web",
                                description = "Inject Matte Obsidian + Acid Lime CSS inside Nyaa Live Portal",
                                icon = Icons.Default.DarkMode,
                                trailingContent = {
                                    Switch(
                                        checked = brokerState.webPortalDarkCss,
                                        onCheckedChange = { prefs.setWebPortalDarkCss(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = AcidLime)
                                    )
                                }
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
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "Pinned Downloader App",
                                description = "${installedClients.size} compatible torrent/download apps detected",
                                currentValue = pinnedClientName,
                                icon = Icons.Default.Launch,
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
                                    Text("Parallel .torrent Verify Concurrency", style = AppTypography.BodySmall, color = TextPrimary)
                                    Text("${brokerState.maxConcurrentRelays}", style = AppTypography.numericSpeed, color = AcidLime)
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
                                    colors = SliderDefaults.colors(thumbColor = AcidLime, activeTrackColor = AcidLime)
                                )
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
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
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
                                        colors = SwitchDefaults.colors(checkedThumbColor = AcidLime)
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

            // 4. Remote Relay Servers (Aria2 JSON-RPC & qBittorrent WebUI)
            item {
                Column {
                    AniSectionHeader(
                        title = "Remote NAS / PC Relay Servers",
                        subtitle = "Push single or batch torrents directly to Aria2 or qBittorrent"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Dns, contentDescription = null, tint = SoftLavender)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("Aria2 JSON-RPC", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                            }
                            OutlinedTextField(
                                value = aria2Url,
                                onValueChange = { aria2Url = it },
                                label = { Text("RPC Endpoint (e.g. http://192.168.1.50:6800/jsonrpc)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = aria2Secret,
                                onValueChange = { aria2Secret = it },
                                label = { Text("RPC Secret Token (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(6.dp))
                            Text("qBittorrent WebUI v2", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                            OutlinedTextField(
                                value = qbitUrl,
                                onValueChange = { qbitUrl = it },
                                label = { Text("WebUI Base URL (e.g. http://192.168.1.50:8080)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = qbitUser,
                                    onValueChange = { qbitUser = it },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = qbitPass,
                                    onValueChange = { qbitPass = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        prefs.setAria2Config(aria2Url, aria2Secret)
                                        prefs.setQbittorrentConfig(qbitUrl, qbitUser, qbitPass)
                                        Toast.makeText(context, "Saved Aria2 & qBittorrent settings", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AcidLime, contentColor = InkOnAccent),
                                    shape = AppShapes.pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Servers", fontWeight = FontWeight.Bold, color = InkOnAccent)
                                }

                                Button(
                                    onClick = {
                                        prefs.setAria2Config(aria2Url, aria2Secret)
                                        prefs.setQbittorrentConfig(qbitUrl, qbitUser, qbitPass)
                                        scope.launch {
                                            val snapshot = prefs.current
                                            val results = mutableListOf<Pair<Boolean, String>>()
                                            if (snapshot.aria2RpcUrl.isNotBlank()) {
                                                results.add(RemoteServerRelay.testAria2Connection(snapshot.aria2RpcUrl, snapshot.aria2RpcSecret))
                                            }
                                            if (snapshot.qbittorrentUrl.isNotBlank()) {
                                                results.add(RemoteServerRelay.testQbittorrentConnection(snapshot))
                                            }
                                            val summary = if (results.isEmpty()) {
                                                false to "Enter Aria2 or qBittorrent URL first"
                                            } else {
                                                val allOk = results.all { it.first }
                                                allOk to results.joinToString(" • ") { it.second }
                                            }
                                            serverVerifyResult = summary
                                            Toast.makeText(context, summary.second, Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SoftLavender, contentColor = InkOnAccent),
                                    shape = AppShapes.pill,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Verify URL", fontWeight = FontWeight.Bold, color = InkOnAccent)
                                }
                            }

                            serverVerifyResult?.let { (ok, msg) ->
                                Text(
                                    text = msg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (ok) com.aniflow.core.ui.theme.SuccessGreen else com.aniflow.core.ui.theme.ErrorRose
                                )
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
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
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
