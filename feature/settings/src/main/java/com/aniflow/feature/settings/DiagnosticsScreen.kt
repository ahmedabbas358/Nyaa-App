package com.aniflow.feature.settings

import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UiFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private data class MirrorPingResult(
    val isReachable: Boolean,
    val statusLabel: String,
    val latencyMs: Long,
    val httpCode: Int?
)

/**
 * DiagnosticsScreen — Real live telemetry & sanitized diagnostics exporter.
 * Every value is measured directly from the device, preferences, filesystem, and live mirror ping.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = AniFlowTheme.colors

    val brokerState by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val collections by remember { UserCollectionsStore.getInstance(context) }.state.collectAsState()
    val activityLog by remember { AppActivityLogStore.getInstance(context) }.state.collectAsState()
    val installedClients = remember { TorrentClientBridge.getInstalledTorrentClients(context) }
    val versionName = remember { GitHubUpdateChecker.getInstalledVersionName(context) }

    val storageStats = remember {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val free = stat.availableBytes
            val total = stat.totalBytes
            val relayCache = directorySizeBytes(File(context.cacheDir, "relay_torrents"))
            val totalCache = directorySizeBytes(context.cacheDir)
            val exportsDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "NyaaFlow/Torrents"
            )
            val exportsSize = directorySizeBytes(exportsDir)
            Triple(free to total, relayCache to totalCache, exportsSize)
        }.getOrNull()
    }

    var isPinging by remember { mutableStateOf(false) }
    var pingResult by remember(brokerState.nyaaMirrorUrl) { mutableStateOf<MirrorPingResult?>(null) }

    val runMirrorPing: () -> Unit = {
        val url = brokerState.nyaaMirrorUrl
        isPinging = true
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                val start = System.currentTimeMillis()
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 6_000
                        readTimeout = 8_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile) NyaaFlow/$versionName")
                    }
                    val code = conn.responseCode
                    val ms = System.currentTimeMillis() - start
                    MirrorPingResult(
                        isReachable = code in 200..399,
                        statusLabel = "HTTP $code",
                        latencyMs = ms,
                        httpCode = code
                    )
                } catch (e: Exception) {
                    val ms = System.currentTimeMillis() - start
                    MirrorPingResult(
                        isReachable = false,
                        statusLabel = e.javaClass.simpleName,
                        latencyMs = ms,
                        httpCode = null
                    )
                } finally {
                    conn?.disconnect()
                }
            }
            pingResult = result
            isPinging = false
            AppActivityLogStore.getInstance(context).record(
                ActivityCategory.SYSTEM,
                "Mirror ping: ${result.statusLabel}",
                "${url} (${result.latencyMs}ms)"
            )
        }
    }

    val buildRedactedReport: () -> String = {
        val (freeTotal, caches, exportsSize) = storageStats ?: Triple(0L to 0L, 0L to 0L, 0L)
        buildString {
            appendLine("=== NyaaFlow Diagnostics Report (Redacted) ===")
            appendLine("App Version: $versionName")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
            appendLine("Theme: ${brokerState.themeMode.name} / ${brokerState.themeAccent.name}")
            appendLine("Active Mirror: ${brokerState.nyaaMirrorUrl}")
            appendLine("Mirror Ping: ${pingResult?.let { "${it.statusLabel} (${it.latencyMs}ms)" } ?: "Not tested"}")
            appendLine("Concurrency Pool: ${brokerState.maxConcurrentRelays}x")
            appendLine("Installed External Clients: ${installedClients.size}")
            appendLine("Remote Servers Configured: Aria2=${brokerState.aria2RpcUrl.isNotBlank()}, qBittorrent=${brokerState.qbittorrentUrl.isNotBlank()}")
            appendLine("Collections: ${collections.favoriteReleases.size} favorites, ${collections.pinnedUploaders.size} uploaders, ${collections.savedSearches.size} saved searches")
            appendLine("Activity Log Entries: ${activityLog.size}")
            appendLine("Internal Free/Total: ${UiFormatters.formatBytes(freeTotal.first)} / ${UiFormatters.formatBytes(freeTotal.second)}")
            appendLine("Relay Cache: ${UiFormatters.formatBytes(caches.first)} | Total Cache: ${UiFormatters.formatBytes(caches.second)}")
            appendLine("Saved Torrents/Exports: ${UiFormatters.formatBytes(exportsSize)}")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("System Diagnostics", style = AppTypography.headline, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            ExternalLinkDispatcher.shareTextSafely(
                                context = context,
                                title = "NyaaFlow Diagnostics",
                                text = buildRedactedReport()
                            )
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Redacted diagnostics report ready to share")
                            }
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Export Diagnostics", tint = colors.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        modifier = modifier
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item {
                Text(
                    text = "Live device telemetry, filesystem usage, and mirror connectivity. Credentials, cookies, and magnet links are always excluded from exports.",
                    style = AppTypography.caption,
                    color = colors.textMuted
                )
            }

            item {
                DiagnosticCard(
                    title = "Application & Environment",
                    icon = Icons.Default.HealthAndSafety,
                    statusText = "v$versionName",
                    isHealthy = true,
                    details = listOf(
                        "App Version" to BidiFormatter.isolateLtr(versionName),
                        "Device" to BidiFormatter.isolateLtr("${Build.MANUFACTURER} ${Build.MODEL}"),
                        "Android SDK" to BidiFormatter.isolateLtr("API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})"),
                        "Theme" to "${brokerState.themeMode.name} • ${brokerState.themeAccent.name}",
                        "Favorites / Saved" to "${collections.favoriteReleases.size} fav • ${collections.savedSearches.size} preset",
                        "Activity Entries" to "${activityLog.size} recorded"
                    )
                )
            }

            item {
                val pingStatus = when {
                    isPinging -> "Testing…"
                    pingResult == null -> "Tap Test"
                    pingResult!!.isReachable -> "${pingResult!!.statusLabel} • ${pingResult!!.latencyMs}ms"
                    else -> "${pingResult!!.statusLabel} • ${pingResult!!.latencyMs}ms"
                }
                DiagnosticCard(
                    title = "Mirror Connectivity",
                    icon = Icons.Default.Wifi,
                    statusText = pingStatus,
                    isHealthy = pingResult?.isReachable ?: true,
                    details = listOf(
                        "Active Mirror" to BidiFormatter.formatUrl(brokerState.nyaaMirrorUrl),
                        "Web Portal Skin" to if (brokerState.webPortalDarkCss) "Adaptive Theme CSS" else "Original Site",
                        "Live Latency" to (pingResult?.let { BidiFormatter.isolateLtr("${it.latencyMs} ms") } ?: "Not measured yet"),
                        "Concurrency Pool" to "${brokerState.maxConcurrentRelays} parallel worker(s)"
                    ),
                    footer = {
                        Button(
                            enabled = !isPinging,
                            onClick = runMirrorPing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            shape = AppShapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(
                                    color = colors.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (isPinging) "Pinging Active Mirror…" else "Run Live Mirror Latency Test", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            item {
                val (freeTotal, caches, exportsSize) = storageStats ?: Triple(0L to 0L, 0L to 0L, 0L)
                val freeBytes = freeTotal.first
                val totalBytes = freeTotal.second
                DiagnosticCard(
                    title = "Storage Subsystem",
                    icon = Icons.Default.Storage,
                    statusText = BidiFormatter.formatSize("${UiFormatters.formatBytes(freeBytes)} Free"),
                    isHealthy = freeBytes > 500L * 1024L * 1024L,
                    details = listOf(
                        "Internal Free" to BidiFormatter.formatSize(UiFormatters.formatBytes(freeBytes)),
                        "Internal Total" to BidiFormatter.formatSize(UiFormatters.formatBytes(totalBytes)),
                        "Relay .torrent Cache" to BidiFormatter.formatSize(UiFormatters.formatBytes(caches.first)),
                        "App Total Cache" to BidiFormatter.formatSize(UiFormatters.formatBytes(caches.second)),
                        "Saved Exports" to BidiFormatter.formatSize(UiFormatters.formatBytes(exportsSize))
                    )
                )
            }

            item {
                val clientSummary = if (installedClients.isEmpty()) {
                    "System picker fallback"
                } else {
                    installedClients.take(4).joinToString(", ") { it.displayName } +
                        if (installedClients.size > 4) " +${installedClients.size - 4}" else ""
                }
                DiagnosticCard(
                    title = "External Relay Engines",
                    icon = Icons.Default.Download,
                    statusText = "${installedClients.size} app(s) detected",
                    isHealthy = true,
                    details = listOf(
                        "Detected Clients" to clientSummary,
                        "Pinned Default" to (brokerState.preferredClientPackage.ifBlank { "Auto / Ask" }),
                        "Aria2 JSON-RPC" to if (brokerState.aria2RpcUrl.isNotBlank()) "Configured" else "Not configured",
                        "qBittorrent WebUI" to if (brokerState.qbittorrentUrl.isNotBlank()) "Configured" else "Not configured"
                    )
                )
            }
        }
    }
}

@Composable
private fun DiagnosticCard(
    title: String,
    icon: ImageVector,
    statusText: String,
    isHealthy: Boolean,
    details: List<Pair<String, String>>,
    footer: (@Composable () -> Unit)? = null
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(title, style = AppTypography.subheadline, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (isHealthy) AppSemanticColors.success else AppSemanticColors.error,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        statusText,
                        style = AppTypography.caption,
                        color = if (isHealthy) AppSemanticColors.success else AppSemanticColors.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                details.forEach { (key, value) ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(key, style = AppTypography.caption, color = colors.textMuted)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = value,
                            style = AppTypography.caption,
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (footer != null) {
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                footer()
            }
        }
    }
}
