package com.aniflow.core.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aniflow.core.network.NyaaSessionCookieStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.VibrantLavender
import com.aniflow.core.ui.util.TorrentClientBridge
import org.json.JSONArray

/**
 * Selected row item captured directly from the live Nyaa.si HTML table via JS multi-select injection.
 */
data class NyaaWebSelectedTorrent(
    val title: String,
    val magnetUrl: String?,
    val torrentUrl: String?
)

private class NyaaWebJsBridge(
    private val onSelectionChanged: (List<NyaaWebSelectedTorrent>) -> Unit
) {
    @JavascriptInterface
    fun onMultiSelectUpdate(jsonPayload: String) {
        val parsed = runCatching {
            val arr = JSONArray(jsonPayload)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val magnet = obj.optString("magnet").trim().takeIf { it.startsWith("magnet:?") }
                    val torrent = obj.optString("torrent").trim().takeIf { it.isNotBlank() }
                    if (title.isNotBlank() && (magnet != null || torrent != null)) {
                        add(NyaaWebSelectedTorrent(title, magnet, torrent))
                    }
                }
            }
        }.getOrDefault(emptyList())
        onSelectionChanged(parsed)
    }
}

/**
 * Full Interactive & Background-Synced Live Nyaa.si Portal.
 * - Syncs DDoS-Guard clearance & login cookies cleanly into OkHttp `NyaaSessionCookieStore`
 * - Handles all Nyaa.si site actions (filters, search, sorts, `/user/`, `/view/`, `/rules`, comments)
 * - Intercepts `magnet:` and `.torrent` links cleanly into Multi-Download Broker Modal
 * - Injects a native Multi-Select checkbox column right onto Nyaa search tables for batch relay!
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NyaaWebPortalScreen(
    initialUrl: String? = null,
    onClose: (() -> Unit)? = null,
    onSyncComplete: () -> Unit = {},
    onStageBatch: ((List<Pair<String, String>>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val colors = AniFlowTheme.colors

    val startUrl = remember(initialUrl, brokerSettings.nyaaMirrorUrl) {
        initialUrl?.takeIf { it.isNotBlank() } ?: brokerSettings.nyaaMirrorUrl
    }

    var currentUrl by remember { mutableStateOf(startUrl) }
    var pageTitle by remember { mutableStateOf("Nyaa.si Live Portal") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var multiSelectEnabled by remember { mutableStateOf(true) }
    var mirrorMenuExpanded by remember { mutableStateOf(false) }

    val selectedWebItems = remember { mutableStateListOf<NyaaWebSelectedTorrent>() }
    var dispatchModalItems by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var dispatchModalTorrents by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var dispatchModalTitle by remember { mutableStateOf("Nyaa Web Selection") }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val jsBridge = remember {
        NyaaWebJsBridge { list ->
            webViewRef?.post {
                selectedWebItems.clear()
                selectedWebItems.addAll(list)
            }
        }
    }

    BackHandler(enabled = onClose != null || canGoBack) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose?.invoke()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching { wv.removeJavascriptInterface("NyaaFlowBridge") }
                runCatching { wv.stopLoading() }
                runCatching { wv.destroy() }
            }
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Sleek Obsidian Bento Top Browser Bar
        Surface(
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onClose != null) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Portal", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AcidLime),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Public, contentDescription = "Live Nyaa Portal", tint = InkOnAccent, modifier = Modifier.size(18.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pageTitle.ifBlank { "Nyaa.si Live Portal" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUrl,
                            fontSize = 10.sp,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Reference-style paired `< >` Navigation Pill
                    Surface(
                        color = if (colors.isDark) Color(0xFFF6F6FA) else colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            IconButton(
                                onClick = { webViewRef?.goBack() },
                                enabled = canGoBack,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = if (canGoBack) InkOnAccent else InkOnAccent.copy(alpha = 0.25f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { webViewRef?.goForward() },
                                enabled = canGoForward,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Forward",
                                    tint = if (canGoForward) InkOnAccent else InkOnAccent.copy(alpha = 0.25f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { webViewRef?.reload() },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceVariant)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = colors.textPrimary, modifier = Modifier.size(17.dp))
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Quick Portal Mode Pills (Multi-Select Overlay + Obsidian CSS + External Browser)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (multiSelectEnabled) AcidLime else colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            multiSelectEnabled = !multiSelectEnabled
                            webViewRef?.evaluateJavascript(
                                if (multiSelectEnabled) INJECT_MULTISELECT_JS else CLEAR_MULTISELECT_JS,
                                null
                            )
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.SelectAll,
                                contentDescription = null,
                                tint = if (multiSelectEnabled) InkOnAccent else colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Multi-Select",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (multiSelectEnabled) InkOnAccent else colors.textSecondary
                            )
                        }
                    }

                    Surface(
                        color = if (brokerSettings.webPortalDarkCss) SoftLavender else colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            val next = !brokerSettings.webPortalDarkCss
                            prefs.setWebPortalDarkCss(next)
                            if (next) {
                                webViewRef?.evaluateJavascript(INJECT_DARK_CSS_JS, null)
                            } else {
                                webViewRef?.reload()
                            }
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.DarkMode,
                                contentDescription = null,
                                tint = if (brokerSettings.webPortalDarkCss) InkOnAccent else colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Obsidian Skin",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (brokerSettings.webPortalDarkCss) InkOnAccent else colors.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Quick Mirror Switcher Pill
                    Box {
                        val activeHost = remember(brokerSettings.nyaaMirrorUrl) {
                            runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull() ?: "nyaa.si"
                        }
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable { mirrorMenuExpanded = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = AcidLime, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(activeHost, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            }
                        }
                        DropdownMenu(
                            expanded = mirrorMenuExpanded,
                            onDismissRequest = { mirrorMenuExpanded = false }
                        ) {
                            listOf("https://nyaa.si/", "https://nyaa.land/", "https://nyaa.iss.one/").forEach { mirror ->
                                DropdownMenuItem(
                                    text = { Text(mirror.removePrefix("https://").trimEnd('/')) },
                                    onClick = {
                                        mirrorMenuExpanded = false
                                        prefs.setNyaaMirror(mirror)
                                        currentUrl = mirror
                                        webViewRef?.loadUrl(mirror)
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            TorrentClientBridge.openWebPage(context, currentUrl)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("External", fontSize = 11.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = AcidLime,
                trackColor = colors.surfaceVariant
            )
        }

        // WebView Viewport + Floating Batch Relay Tray
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        val cookieMgr = CookieManager.getInstance()
                        cookieMgr.setAcceptCookie(true)
                        cookieMgr.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString =
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
                        }

                        addJavascriptInterface(jsBridge, "NyaaFlowBridge")

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress < 100
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                isLoading = true
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    runCatching {
                                        val rawCookies = CookieManager.getInstance().getCookie(url)
                                        if (!rawCookies.isNullOrBlank()) {
                                            NyaaSessionCookieStore.seedCookieHeader(url, rawCookies)
                                            onSyncComplete()
                                        }
                                        CookieManager.getInstance().flush()
                                    }
                                }
                                if (brokerSettings.webPortalDarkCss) {
                                    view?.evaluateJavascript(INJECT_DARK_CSS_JS, null)
                                }
                                if (multiSelectEnabled) {
                                    view?.evaluateJavascript(INJECT_MULTISELECT_JS, null)
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString() ?: return false
                                return handleInterceptedUrl(target)
                            }

                            private fun handleInterceptedUrl(url: String): Boolean {
                                val lower = url.lowercase()
                                if (lower.startsWith("magnet:?")) {
                                    val name = UriParamHelper.extractDn(url) ?: "Magnet Release"
                                    dispatchModalTitle = name
                                    dispatchModalItems = listOf(name to url)
                                    dispatchModalTorrents = emptyList()
                                    return true
                                }
                                if (lower.contains("/download/") && lower.endsWith(".torrent")) {
                                    val id = url.substringAfterLast("/").substringBefore(".torrent")
                                    val label = "Nyaa #$id"
                                    dispatchModalTitle = label
                                    dispatchModalItems = listOf(label to url)
                                    dispatchModalTorrents = listOf(label to url)
                                    return true
                                }
                                return false
                            }
                        }

                        loadUrl(startUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Multi-Select Relay Bar when items checked directly on Nyaa.si!
            androidx.compose.animation.AnimatedVisibility(
                visible = selectedWebItems.isNotEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
            ) {
                Surface(
                    color = AcidLime,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckBox, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${selectedWebItems.size} selected on Nyaa",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = InkOnAccent
                                )
                                Text(
                                    text = "Ready for batch external relay",
                                    fontSize = 10.sp,
                                    color = InkOnAccent.copy(alpha = 0.75f)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onStageBatch != null) {
                                Surface(
                                    color = SoftLavender,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clickable {
                                            val items = selectedWebItems.mapNotNull { item ->
                                                val link = item.magnetUrl ?: item.torrentUrl ?: return@mapNotNull null
                                                item.title to link
                                            }
                                            if (items.isNotEmpty()) {
                                                onStageBatch(items)
                                            }
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(Icons.Default.PlaylistAdd, contentDescription = "Stage", tint = InkOnAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stage", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkOnAccent)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val magnetsOrTorrents = selectedWebItems.mapNotNull { item ->
                                        val link = item.magnetUrl ?: item.torrentUrl ?: return@mapNotNull null
                                        item.title to link
                                    }
                                    val torrentsOnly = selectedWebItems.mapNotNull { item ->
                                        item.torrentUrl?.let { item.title to it }
                                    }
                                    dispatchModalTitle = "Nyaa Portal Batch (${selectedWebItems.size})"
                                    dispatchModalItems = magnetsOrTorrents
                                    dispatchModalTorrents = torrentsOnly
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = InkOnAccent,
                                    contentColor = AcidLime
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Relay All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    dispatchModalItems?.let { itemsToDispatch ->
        TorrentClientDispatchModal(
            batchTitle = dispatchModalTitle,
            items = itemsToDispatch,
            torrentFallbackItems = dispatchModalTorrents,
            onDismiss = { dispatchModalItems = null }
        )
    }
}

private object UriParamHelper {
    fun extractDn(magnet: String): String? {
        return runCatching {
            val rawDn = Regex("""[?&]dn=([^&]+)""").find(magnet)?.groupValues?.getOrNull(1) ?: return null
            java.net.URLDecoder.decode(rawDn, "UTF-8")
        }.getOrNull()
    }
}

private val INJECT_DARK_CSS_JS = """
(function() {
  var id = 'nyaaflow-obsidian-css';
  if (document.getElementById(id)) return;
  var style = document.createElement('style');
  style.id = id;
  style.innerHTML = `
    html, body { background-color: #0E0E11 !important; color: #F5F5F7 !important; }
    .navbar, .navbar-default, .navbar-inverse, footer { background-color: #17171C !important; border-color: #2D2D38 !important; }
    .container, .panel, .panel-body, .panel-footer, .table { background-color: #17171C !important; color: #F5F5F7 !important; border-color: #2D2D38 !important; }
    .panel-default > .panel-heading { background-color: #22222B !important; color: #F5F5F7 !important; border-color: #2D2D38 !important; }
    .panel-success > .panel-heading { background-color: #163329 !important; color: #34D399 !important; }
    .panel-danger > .panel-heading { background-color: #36191D !important; color: #EF4444 !important; }
    .table-striped > tbody > tr:nth-of-type(odd), .table > tbody > tr.default { background-color: #1B1B22 !important; }
    .table > tbody > tr.success { background-color: #142B22 !important; }
    .table > tbody > tr.danger { background-color: #2B171B !important; }
    .table > tbody > tr > td, .table > thead > tr > th { border-top: 1px solid #2D2D38 !important; color: #F5F5F7 !important; }
    a { color: #D5EE64 !important; }
    .btn-primary, .pagination > .active > a { background-color: #A99DF5 !important; border-color: #A99DF5 !important; color: #111113 !important; font-weight: 700 !important; }
    input, select, textarea, .form-control { background-color: #25252E !important; color: #F5F5F7 !important; border-color: #2D2D38 !important; }
    kbd, code, pre { background-color: #25252E !important; color: #D8CBF9 !important; }
  `;
  document.head.appendChild(style);
})();
""".trimIndent()

private val CLEAR_MULTISELECT_JS = """
(function() {
  document.querySelectorAll('.nf-ms-cell').forEach(function(el){ el.remove(); });
  if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate('[]');
})();
""".trimIndent()

private val INJECT_MULTISELECT_JS = """
(function() {
  var table = document.querySelector('table.torrent-list');
  if (!table) return;
  function notify() {
    var selected = [];
    table.querySelectorAll('tbody tr').forEach(function(row) {
      var cb = row.querySelector('input.nf-ms-cb');
      if (cb && cb.checked) {
        var links = Array.from(row.querySelectorAll('td a'));
        var titleEl = links.filter(function(a){ return (a.getAttribute('href') || '').indexOf('/view/') !== -1 && (a.textContent || '').trim().length > 0; }).pop();
        var magEl = row.querySelector('a[href^="magnet:?"]');
        var torEl = row.querySelector('a[href*="/download/"][href$=".torrent"]');
        selected.push({
          title: titleEl ? (titleEl.getAttribute('title') || titleEl.textContent.trim()) : 'Torrent',
          magnet: magEl ? magEl.href : '',
          torrent: torEl ? torEl.href : ''
        });
      }
    });
    if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate(JSON.stringify(selected));
  }

  var headRow = table.querySelector('thead tr');
  if (headRow && !headRow.querySelector('.nf-ms-cell')) {
    var th = document.createElement('th');
    th.className = 'nf-ms-cell text-center';
    th.style.width = '32px';
    var masterCb = document.createElement('input');
    masterCb.type = 'checkbox';
    masterCb.title = 'Select all on page';
    masterCb.style.accentColor = '#D5EE64';
    masterCb.style.transform = 'scale(1.2)';
    masterCb.addEventListener('change', function() {
      table.querySelectorAll('input.nf-ms-cb').forEach(function(cb) { cb.checked = masterCb.checked; });
      notify();
    });
    th.appendChild(masterCb);
    headRow.insertBefore(th, headRow.firstChild);
  }

  table.querySelectorAll('tbody tr').forEach(function(row) {
    if (row.querySelector('.nf-ms-cell')) return;
    var td = document.createElement('td');
    td.className = 'nf-ms-cell text-center';
    td.style.verticalAlign = 'middle';
    var cb = document.createElement('input');
    cb.type = 'checkbox';
    cb.className = 'nf-ms-cb';
    cb.style.accentColor = '#D5EE64';
    cb.style.transform = 'scale(1.25)';
    cb.addEventListener('change', notify);
    td.appendChild(cb);
    row.insertBefore(td, row.firstChild);
  });
})();
""".trimIndent()
