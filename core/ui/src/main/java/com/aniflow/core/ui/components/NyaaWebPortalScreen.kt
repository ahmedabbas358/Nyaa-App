package com.aniflow.core.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ViewAgenda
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aniflow.core.network.NyaaSessionCookieStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.util.TorrentClientBridge
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Selected row item captured directly from the live Nyaa.si HTML table via JS injection.
 */
data class NyaaWebSelectedTorrent(
    val title: String,
    val magnetUrl: String?,
    val torrentUrl: String?
)

internal interface NyaaPortalCallbacks {
    fun onSelectionChanged(items: List<NyaaWebSelectedTorrent>)
    fun onQuickRelay(item: NyaaWebSelectedTorrent)
    fun onQuickStage(item: NyaaWebSelectedTorrent)
    fun onProgress(progress: Int)
    fun onTitle(title: String)
    fun onUrlChanged(url: String)
    fun onNavState(canBack: Boolean, canForward: Boolean)
    fun onInterceptLink(title: String, link: String, isTorrent: Boolean)
    fun onSyncComplete()
    fun shouldApplyDarkCss(): Boolean
    fun shouldApplyMobileFit(): Boolean
    fun shouldApplyMultiSelect(): Boolean
    fun isDarkTheme(): Boolean
    fun accentHex(): String
}

private class NyaaWebJsBridge(
    private val pool: NyaaWebViewPool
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
        pool.dispatchSelectionChanged(parsed)
    }

    @JavascriptInterface
    fun onQuickRelay(title: String, magnet: String, torrent: String) {
        val cleanTitle = title.trim().ifBlank { "Nyaa Release" }
        val cleanMagnet = magnet.trim().takeIf { it.startsWith("magnet:?", ignoreCase = true) }
        val cleanTorrent = torrent.trim().takeIf { it.isNotBlank() }
        if (cleanMagnet != null || cleanTorrent != null) {
            pool.dispatchQuickRelay(NyaaWebSelectedTorrent(cleanTitle, cleanMagnet, cleanTorrent))
        }
    }

    @JavascriptInterface
    fun onQuickStage(title: String, magnet: String, torrent: String) {
        val cleanTitle = title.trim().ifBlank { "Nyaa Release" }
        val cleanMagnet = magnet.trim().takeIf { it.startsWith("magnet:?", ignoreCase = true) }
        val cleanTorrent = torrent.trim().takeIf { it.isNotBlank() }
        if (cleanMagnet != null || cleanTorrent != null) {
            pool.dispatchQuickStage(NyaaWebSelectedTorrent(cleanTitle, cleanMagnet, cleanTorrent))
        }
    }
}

/**
 * Activity-scoped persistent WebView pool for Nyaa Live Portal.
 * Keeps DOM, scroll position, and DDoS-Guard clearance instant across tab switches without leaks.
 */
@SuppressLint("SetJavaScriptEnabled")
object NyaaWebViewPool {
    private var retainedWebView: WebView? = null
    private var contextWrapper: MutableContextWrapper? = null
    private var callbacks: NyaaPortalCallbacks? = null

    var currentUrl: String = ""
        private set
    var pageTitle: String = "Nyaa.si Live Portal"
        private set
    var canGoBack: Boolean = false
        private set
    var canGoForward: Boolean = false
        private set

    internal fun bindCallbacks(listener: NyaaPortalCallbacks) {
        callbacks = listener
    }

    internal fun unbindCallbacks(context: Context) {
        callbacks = null
        contextWrapper?.let { wrapper ->
            val appCtx = context.applicationContext
            if (wrapper.baseContext !== appCtx) {
                wrapper.baseContext = appCtx
            }
        }
    }

    internal fun dispatchSelectionChanged(items: List<NyaaWebSelectedTorrent>) {
        retainedWebView?.post {
            callbacks?.onSelectionChanged(items)
        }
    }

    internal fun dispatchQuickRelay(item: NyaaWebSelectedTorrent) {
        retainedWebView?.post {
            callbacks?.onQuickRelay(item)
        }
    }

    internal fun dispatchQuickStage(item: NyaaWebSelectedTorrent) {
        retainedWebView?.post {
            callbacks?.onQuickStage(item)
        }
    }

    fun obtain(
        context: Context,
        targetUrl: String,
        forceNavigateUrl: String?,
        mobileFitEnabled: Boolean
    ): WebView {
        val existing = retainedWebView
        if (existing != null) {
            contextWrapper?.let { wrapper ->
                if (wrapper.baseContext !== context) {
                    wrapper.baseContext = context
                }
            }
            (existing.parent as? ViewGroup)?.removeView(existing)
            applyViewportMode(existing, mobileFitEnabled)
            if (!forceNavigateUrl.isNullOrBlank() && !forceNavigateUrl.equals(currentUrl, ignoreCase = true)) {
                existing.loadUrl(forceNavigateUrl)
            }
            return existing
        }

        val wrapper = MutableContextWrapper(context)
        contextWrapper = wrapper

        val wv = WebView(wrapper).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0E0E11"))
            val cookieMgr = CookieManager.getInstance()
            cookieMgr.setAcceptCookie(true)
            cookieMgr.setAcceptThirdPartyCookies(this, true)

            this.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
            }

            addJavascriptInterface(NyaaWebJsBridge(this@NyaaWebViewPool), "NyaaFlowBridge")

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    callbacks?.onProgress(newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        pageTitle = title
                        callbacks?.onTitle(title)
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        callbacks?.onUrlChanged(url)
                    }
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    callbacks?.onNavState(canGoBack, canGoForward)
                    callbacks?.onProgress(15)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    injectEnhancements(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    callbacks?.onProgress(100)
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    callbacks?.onNavState(canGoBack, canGoForward)

                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        callbacks?.onUrlChanged(url)
                        runCatching {
                            val rawCookies = CookieManager.getInstance().getCookie(url)
                            if (!rawCookies.isNullOrBlank()) {
                                NyaaSessionCookieStore.seedCookieHeader(url, rawCookies)
                                callbacks?.onSyncComplete()
                            }
                            CookieManager.getInstance().flush()
                        }
                    }
                    injectEnhancements(view)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString() ?: return false
                    return handleInterceptedUrl(target)
                }

                private fun injectEnhancements(view: WebView?) {
                    if (view == null) return
                    val isDark = callbacks?.isDarkTheme() != false
                    val accent = callbacks?.accentHex() ?: "#D5EE64"
                    val applySkin = callbacks?.shouldApplyDarkCss() != false
                    val applyMobile = callbacks?.shouldApplyMobileFit() != false
                    applyViewportMode(view, applyMobile)
                    view.evaluateJavascript(TAG_TABLE_CELLS_JS, null)
                    applyThemeAndMobileCss(
                        view = view,
                        isDark = isDark,
                        accentHex = accent,
                        applySkin = applySkin,
                        applyMobileFit = applyMobile
                    )
                    if (callbacks?.shouldApplyMultiSelect() != false) {
                        view.evaluateJavascript(buildMultiSelectJs(accent), null)
                    } else {
                        view.evaluateJavascript(INJECT_ROW_ACTIONS_ONLY_JS, null)
                    }
                }

                private fun handleInterceptedUrl(url: String): Boolean {
                    val lower = url.lowercase()
                    if (lower.startsWith("magnet:?")) {
                        val name = UriParamHelper.extractDn(url) ?: "Magnet Release"
                        callbacks?.onInterceptLink(name, url, false)
                        return true
                    }
                    if (lower.contains("/download/") && lower.endsWith(".torrent")) {
                        val id = url.substringAfterLast("/").substringBefore(".torrent")
                        val label = "Nyaa #$id"
                        callbacks?.onInterceptLink(label, url, true)
                        return true
                    }
                    return false
                }
            }

            currentUrl = targetUrl
            loadUrl(targetUrl)
        }

        retainedWebView = wv
        return wv
    }

    fun applyThemeAndMobileCss(
        view: WebView,
        isDark: Boolean,
        accentHex: String,
        applySkin: Boolean,
        applyMobileFit: Boolean
    ) {
        view.evaluateJavascript(TAG_TABLE_CELLS_JS, null)
        if (applySkin) {
            view.evaluateJavascript(buildAdaptiveThemeCssJs(isDark = isDark, accentHex = accentHex), null)
        } else {
            view.evaluateJavascript(CLEAR_DARK_CSS_JS, null)
        }
        if (applyMobileFit) {
            view.evaluateJavascript(
                buildMobileFitCssJs(isDark = if (applySkin) isDark else false, accentHex = accentHex),
                null
            )
        } else {
            view.evaluateJavascript(CLEAR_MOBILE_FIT_CSS_JS, null)
        }
    }

    fun applyViewportMode(webView: WebView, mobileFitEnabled: Boolean) {
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = true
        val viewportContent = if (mobileFitEnabled) {
            "width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes"
        } else {
            "width=1100, initial-scale=0.45, maximum-scale=3.0, user-scalable=yes"
        }
        val js = """
            (function() {
              var meta = document.getElementById('nyaaflow-viewport') || document.querySelector('meta[name="viewport"]');
              if (!meta) {
                meta = document.createElement('meta');
                meta.name = 'viewport';
                if (document.head) document.head.appendChild(meta);
              }
              meta.id = 'nyaaflow-viewport';
              meta.setAttribute('content', '$viewportContent');
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun destroy() {
        val wv = retainedWebView
        retainedWebView = null
        callbacks = null
        contextWrapper = null
        if (wv != null) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.removeJavascriptInterface("NyaaFlowBridge") }
            runCatching { wv.stopLoading() }
            runCatching { wv.destroy() }
        }
    }
}

/**
 * Integrated Live Nyaa.si Mobile Browser & Batch Broker Portal:
 * - Zero double status-bar insets & sits cleanly above `LocalBottomBarPadding`
 * - Interactive Search / URL pill (search Nyaa or jump to any URL directly)
 * - CSS Mobile Cards transformation (turns cramped Bootstrap table rows into Obsidian Bento cards)
 * - High-specificity dark mode overriding Trusted green & Remake red cleanly
 * - Persistent session (`NyaaWebViewPool`) syncing DDoS-Guard clearance cookies into OkHttp
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NyaaWebPortalScreen(
    initialUrl: String? = null,
    onClose: (() -> Unit)? = null,
    onSyncComplete: () -> Unit = {},
    onQuickStage: ((String, String) -> Unit)? = null,
    onStageBatch: ((List<Pair<String, String>>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val colors = AniFlowTheme.colors
    val bottomDockPadding = LocalBottomBarPadding.current

    val defaultMirrorUrl = remember(initialUrl, brokerSettings.nyaaMirrorUrl) {
        initialUrl?.takeIf { it.isNotBlank() } ?: brokerSettings.nyaaMirrorUrl
    }

    var currentUrl by remember {
        mutableStateOf(
            initialUrl?.takeIf { it.isNotBlank() }
                ?: NyaaWebViewPool.currentUrl.takeIf { it.isNotBlank() }
                ?: defaultMirrorUrl
        )
    }
    var pageTitle by remember {
        mutableStateOf(NyaaWebViewPool.pageTitle.ifBlank { "Nyaa.si Live Portal" })
    }
    var isEditingAddress by remember { mutableStateOf(false) }
    var addressInput by remember { mutableStateOf("") }

    var loadProgress by remember { mutableIntStateOf(100) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(NyaaWebViewPool.canGoBack) }
    var canGoForward by remember { mutableStateOf(NyaaWebViewPool.canGoForward) }
    var multiSelectEnabled by remember { mutableStateOf(true) }
    var mobileCardsEnabled by remember { mutableStateOf(true) }
    var mirrorMenuExpanded by remember { mutableStateOf(false) }

    val selectedWebItems = remember { mutableStateListOf<NyaaWebSelectedTorrent>() }
    var dispatchModalItems by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var dispatchModalTorrents by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var dispatchModalTitle by remember { mutableStateOf("Nyaa Web Selection") }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastAppliedInitialUrl by remember { mutableStateOf(initialUrl) }

    val callbackBridge = remember {
        object : NyaaPortalCallbacks {
            override fun onSelectionChanged(items: List<NyaaWebSelectedTorrent>) {
                selectedWebItems.clear()
                selectedWebItems.addAll(items)
            }

            override fun onQuickRelay(item: NyaaWebSelectedTorrent) {
                val primaryLink = item.magnetUrl ?: item.torrentUrl ?: return
                dispatchModalTitle = item.title
                dispatchModalItems = listOf(item.title to primaryLink)
                dispatchModalTorrents = item.torrentUrl?.let { listOf(item.title to it) } ?: emptyList()
            }

            override fun onQuickStage(item: NyaaWebSelectedTorrent) {
                val link = item.magnetUrl ?: item.torrentUrl ?: return
                onQuickStage?.invoke(item.title, link)
                Toast.makeText(context, "Staged: ${item.title.take(36)}", Toast.LENGTH_SHORT).show()
            }

            override fun onProgress(progress: Int) {
                loadProgress = progress
                isLoading = progress in 1..99
            }

            override fun onTitle(title: String) {
                pageTitle = title
            }

            override fun onUrlChanged(url: String) {
                currentUrl = url
            }

            override fun onNavState(canBack: Boolean, canForward: Boolean) {
                canGoBack = canBack
                canGoForward = canForward
            }

            override fun onInterceptLink(title: String, link: String, isTorrent: Boolean) {
                dispatchModalTitle = title
                dispatchModalItems = listOf(title to link)
                dispatchModalTorrents = if (isTorrent) listOf(title to link) else emptyList()
            }

            override fun onSyncComplete() {
                onSyncComplete()
            }

            override fun shouldApplyDarkCss(): Boolean = brokerSettings.webPortalDarkCss
            override fun shouldApplyMobileFit(): Boolean = mobileCardsEnabled
            override fun shouldApplyMultiSelect(): Boolean = multiSelectEnabled
            override fun isDarkTheme(): Boolean = colors.isDark
            override fun accentHex(): String = colors.accentHex
        }
    }

    SideEffect {
        NyaaWebViewPool.bindCallbacks(callbackBridge)
    }

    LaunchedEffect(colors.isDark, colors.accentHex, brokerSettings.webPortalDarkCss, mobileCardsEnabled, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.setBackgroundColor(colors.background.toArgb())
        NyaaWebViewPool.applyThemeAndMobileCss(
            view = wv,
            isDark = colors.isDark,
            accentHex = colors.accentHex,
            applySkin = brokerSettings.webPortalDarkCss,
            applyMobileFit = mobileCardsEnabled
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            NyaaWebViewPool.unbindCallbacks(context)
        }
    }

    BackHandler(enabled = isEditingAddress || onClose != null || canGoBack) {
        when {
            isEditingAddress -> isEditingAddress = false
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onClose?.invoke()
        }
    }

    val submitAddressOrSearch = {
        val raw = addressInput.trim()
        isEditingAddress = false
        focusManager.clearFocus()
        if (raw.isNotBlank()) {
            val resolved = when {
                raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
                raw.contains('.') && !raw.contains(' ') -> "https://$raw"
                else -> {
                    val base = brokerSettings.nyaaMirrorUrl.trimEnd('/')
                    "$base/?f=0&c=0_0&q=${URLEncoder.encode(raw, "UTF-8")}"
                }
            }
            currentUrl = resolved
            webViewRef?.loadUrl(resolved)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Unified Single-Inset Top Browser & Search Bar
        Surface(
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 6.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isEditingAddress) {
                        if (onClose != null) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceVariant)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Portal", tint = colors.textPrimary, modifier = Modifier.size(17.dp))
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Public, contentDescription = "Live Nyaa Portal", tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    // Interactive Search / URL Bar (expands full width when editing)
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (isEditingAddress) colors.primary else colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(if (isEditingAddress) 40.dp else 36.dp)
                            .clickable {
                                if (!isEditingAddress) {
                                    addressInput = ""
                                    isEditingAddress = true
                                }
                            }
                    ) {
                        if (isEditingAddress) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = addressInput,
                                    onValueChange = { addressInput = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(colors.primary),
                                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { submitAddressOrSearch() }),
                                    decorationBox = { innerTextField ->
                                        if (addressInput.isEmpty()) {
                                            Text("Search Nyaa or paste https://… URL", fontSize = 12.sp, color = colors.textMuted, maxLines = 1)
                                        }
                                        innerTextField()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = submitAddressOrSearch,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = "Go", tint = colors.primary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { isEditingAddress = false; focusManager.clearFocus() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = colors.textMuted, modifier = Modifier.size(15.dp))
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = pageTitle.ifBlank { currentUrl },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (!isEditingAddress) {
                        // Compact paired `< >` Nav Pill
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 3.dp)
                            ) {
                                IconButton(
                                    onClick = { webViewRef?.goBack() },
                                    enabled = canGoBack,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = if (canGoBack) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { webViewRef?.goForward() },
                                    enabled = canGoForward,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Forward",
                                        tint = if (canGoForward) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                                        modifier = Modifier.size(15.dp)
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
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Horizontally Scrollable Single-Line Utility & Quick Filter Pills
                val activeBaseMirror = brokerSettings.nyaaMirrorUrl.trimEnd('/')
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        PortalControlPill(
                            label = "Multi-Select",
                            icon = Icons.Default.SelectAll,
                            active = multiSelectEnabled,
                            activeContainer = colors.primary,
                            activeContent = colors.onPrimary,
                            onClick = {
                                multiSelectEnabled = !multiSelectEnabled
                                webViewRef?.evaluateJavascript(
                                    if (multiSelectEnabled) buildMultiSelectJs(colors.accentHex) else CLEAR_MULTISELECT_JS,
                                    null
                                )
                            }
                        )
                    }

                    item {
                        PortalControlPill(
                            label = "Mobile Cards",
                            icon = Icons.Default.ViewAgenda,
                            active = mobileCardsEnabled,
                            activeContainer = colors.primary,
                            activeContent = colors.onPrimary,
                            onClick = {
                                val next = !mobileCardsEnabled
                                mobileCardsEnabled = next
                                webViewRef?.let { wv ->
                                    NyaaWebViewPool.applyViewportMode(wv, next)
                                    NyaaWebViewPool.applyThemeAndMobileCss(
                                        view = wv,
                                        isDark = colors.isDark,
                                        accentHex = colors.accentHex,
                                        applySkin = brokerSettings.webPortalDarkCss,
                                        applyMobileFit = next
                                    )
                                }
                            }
                        )
                    }

                    item {
                        PortalControlPill(
                            label = if (colors.isDark) "Dark Skin" else "Day Skin",
                            icon = Icons.Default.DarkMode,
                            active = brokerSettings.webPortalDarkCss,
                            activeContainer = colors.primarySubtle,
                            activeContent = colors.primary,
                            onClick = {
                                val next = !brokerSettings.webPortalDarkCss
                                prefs.setWebPortalDarkCss(next)
                                webViewRef?.let { wv ->
                                    NyaaWebViewPool.applyThemeAndMobileCss(
                                        view = wv,
                                        isDark = colors.isDark,
                                        accentHex = colors.accentHex,
                                        applySkin = next,
                                        applyMobileFit = mobileCardsEnabled
                                    )
                                }
                            }
                        )
                    }

                    // Quick Nyaa Category / Sort Jump Pills
                    val quickRoutes = listOf(
                        "All Anime" to "$activeBaseMirror/?f=0&c=1_0",
                        "Eng-Sub" to "$activeBaseMirror/?f=0&c=1_2",
                        "Raw" to "$activeBaseMirror/?f=0&c=1_4",
                        "Trusted" to "$activeBaseMirror/?f=2&c=1_2",
                        "Top Seeded" to "$activeBaseMirror/?f=0&c=1_0&s=seeders&o=desc"
                    )
                    quickRoutes.forEach { (label, target) ->
                        item(key = "portal_quick_$label") {
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable {
                                    currentUrl = target
                                    webViewRef?.loadUrl(target)
                                }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    item {
                        Box {
                            val activeHost = remember(brokerSettings.nyaaMirrorUrl) {
                                runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull() ?: "nyaa.si"
                            }
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable { mirrorMenuExpanded = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Public, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = activeHost,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = mirrorMenuExpanded,
                                onDismissRequest = { mirrorMenuExpanded = false }
                            ) {
                                listOf("https://nyaa.si/", "https://nyaa.land/", "https://nyaa.net/", "https://nyaa.iss.one/").forEach { mirror ->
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
                    }

                    item {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.border),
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
                                Text(
                                    text = "External",
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                color = colors.primary,
                trackColor = colors.surfaceVariant
            )
        }

        // Persistent WebView Viewport + Floating Batch Relay Tray
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    NyaaWebViewPool.obtain(
                        context = ctx,
                        targetUrl = defaultMirrorUrl,
                        forceNavigateUrl = initialUrl?.takeIf { it.isNotBlank() },
                        mobileFitEnabled = mobileCardsEnabled
                    ).also { obtained ->
                        obtained.setBackgroundColor(colors.background.toArgb())
                        webViewRef = obtained
                    }
                },
                update = { wv ->
                    if (!initialUrl.isNullOrBlank() && initialUrl != lastAppliedInitialUrl) {
                        lastAppliedInitialUrl = initialUrl
                        if (!initialUrl.equals(NyaaWebViewPool.currentUrl, ignoreCase = true)) {
                            currentUrl = initialUrl
                            wv.loadUrl(initialUrl)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = selectedWebItems.isNotEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = bottomDockPadding + 10.dp)
            ) {
                Surface(
                    color = colors.heroSurface,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = {
                                    selectedWebItems.clear()
                                    webViewRef?.evaluateJavascript(UNCHECK_ALL_JS, null)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.heroOnSurface.copy(alpha = 0.12f))
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear Selection", tint = colors.heroOnSurface, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${selectedWebItems.size} selected",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.heroOnSurface
                                )
                                Text(
                                    text = "Tap Clear or Relay Batch",
                                    fontSize = 10.sp,
                                    color = colors.heroOnSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onStageBatch != null) {
                                Surface(
                                    color = colors.surfaceElevated,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .height(36.dp)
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
                                        Icon(Icons.Default.PlaylistAdd, contentDescription = "Stage", tint = colors.primary, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stage", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                                    containerColor = colors.heroOnSurface,
                                    contentColor = colors.heroSurface
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Relay All", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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

@Composable
private fun PortalControlPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeContainer: Color,
    activeContent: Color,
    onClick: () -> Unit
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = if (active) activeContainer else colors.surfaceVariant,
        shape = RoundedCornerShape(50),
        border = if (active) null else BorderStroke(1.dp, colors.border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeContent else colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) activeContent else colors.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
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

private val CLEAR_DARK_CSS_JS = """
(function() {
  var s = document.getElementById('nyaaflow-obsidian-css');
  if (s) s.remove();
})();
""".trimIndent()

private val TAG_TABLE_CELLS_JS = """
(function() {
  var table = document.querySelector('table.torrent-list');
  if (!table) return;
  table.querySelectorAll('tbody tr').forEach(function(row) {
    var orig = Array.prototype.slice.call(row.querySelectorAll('td:not(.nf-ms-cell)'));
    if (orig.length >= 8) {
      orig[0].classList.add('nf-cat-cell');
      orig[1].classList.add('nf-title-cell');
      orig[2].classList.add('nf-links-cell');
      orig[3].classList.add('nf-size-cell');
      orig[4].classList.add('nf-date-cell');
      orig[5].classList.add('nf-seed-cell');
      orig[6].classList.add('nf-leech-cell');
      orig[7].classList.add('nf-done-cell');
    }
  });
})();
""".trimIndent()

private fun buildAdaptiveThemeCssJs(isDark: Boolean, accentHex: String): String {
    val bg = if (isDark) "#0C0D12" else "#F4F6FA"
    val surface = if (isDark) "#15161E" else "#FFFFFF"
    val surfaceAlt = if (isDark) "#1D1F2A" else "#F8FAFC"
    val variant = if (isDark) "#242736" else "#EAEEF6"
    val border = if (isDark) "#2A2D3D" else "#DCE2EE"
    val textPrimary = if (isDark) "#F5F6FA" else "#0F172A"
    val textSecondary = if (isDark) "#A4A8BA" else "#475569"
    val trustedBg = if (isDark) "#10241C" else "#ECFDF5"
    val trustedBorder = if (isDark) "#1C3D2F" else "#A7F3D0"
    val trustedLink = if (isDark) "#A7F3D0" else "#065F46"
    val dangerBg = if (isDark) "#281418" else "#FEF2F2"
    val dangerBorder = if (isDark) "#452026" else "#FECACA"
    val dangerLink = if (isDark) "#FECACA" else "#991B1B"
    val onAccent = if (isDark) "#111113" else "#FFFFFF"
    val linkTint = if (isDark) "#D8CBF9" else "#4338CA"

    return """
(function() {
  var id = 'nyaaflow-obsidian-css';
  var style = document.getElementById(id) || document.createElement('style');
  style.id = id;
  style.innerHTML = `
    html, body { background-color: $bg !important; color: $textPrimary !important; }
    .navbar, .navbar-default, .navbar-inverse, footer { background-color: $surface !important; border-color: $border !important; color: $textPrimary !important; }
    .navbar-inverse .navbar-brand, .navbar-inverse .navbar-nav > li > a { color: $textPrimary !important; }
    .dropdown-menu { background-color: $surfaceAlt !important; border: 1px solid $border !important; }
    .dropdown-menu > li > a { color: $textPrimary !important; }
    .dropdown-menu > li > a:hover, .dropdown-menu > li > a:focus { background-color: $variant !important; color: $accentHex !important; }
    .container, .panel, .panel-body, .panel-footer, .well { background-color: $surface !important; color: $textPrimary !important; border-color: $border !important; border-radius: 16px !important; }
    .panel-default > .panel-heading { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; border-radius: 14px 14px 0 0 !important; }
    .panel-success > .panel-heading { background-color: $trustedBg !important; color: $trustedLink !important; border-color: $trustedBorder !important; }
    .panel-danger > .panel-heading { background-color: $dangerBg !important; color: $dangerLink !important; border-color: $dangerBorder !important; }
    .table, table.torrent-list { background-color: $surface !important; color: $textPrimary !important; border-color: $border !important; }
    .table > thead > tr > th { background-color: $surfaceAlt !important; color: $textSecondary !important; border-color: $border !important; }
    .table > tbody > tr > td, .table-striped > tbody > tr > td { background-color: $surface !important; border-top: 1px solid $border !important; color: $textPrimary !important; }
    .table-striped > tbody > tr:nth-of-type(odd) > td { background-color: $surfaceAlt !important; }
    .table > tbody > tr.success > td, .table-hover > tbody > tr.success:hover > td { background-color: $trustedBg !important; color: $textPrimary !important; border-top: 1px solid $trustedBorder !important; }
    .table > tbody > tr.danger > td, .table-hover > tbody > tr.danger:hover > td { background-color: $dangerBg !important; color: $textPrimary !important; border-top: 1px solid $dangerBorder !important; }
    .table > tbody > tr > td a[href*="/view/"] { color: $textPrimary !important; font-weight: 700 !important; }
    .table > tbody > tr.success > td a[href*="/view/"] { color: $trustedLink !important; }
    .table > tbody > tr.danger > td a[href*="/view/"] { color: $dangerLink !important; }
    .table > tbody > tr > td a[href^="magnet:"], .table > tbody > tr > td a[href*="/download/"] { color: $accentHex !important; }
    a { color: $linkTint !important; }
    a.comments { background-color: $variant !important; color: $accentHex !important; padding: 2px 7px !important; border-radius: 999px !important; font-weight: 700 !important; }
    .pagination { display: flex !important; flex-wrap: wrap !important; justify-content: center !important; gap: 6px !important; }
    .pagination > li > a, .pagination > li > span {
      background-color: $surface !important; border: 1px solid $border !important; color: $textPrimary !important;
      border-radius: 999px !important; min-width: 36px !important; text-align: center !important; padding: 6px 12px !important;
    }
    .pagination > .active > a { background-color: $accentHex !important; border-color: $accentHex !important; color: $onAccent !important; font-weight: 800 !important; }
    input, select, textarea, .form-control, .btn-default { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; }
    .btn-primary { background-color: $accentHex !important; border-color: $accentHex !important; color: $onAccent !important; font-weight: 700 !important; }
    kbd, code, pre { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; }
    #torrent-description img, .panel-body img { max-width: 100% !important; height: auto !important; border-radius: 12px !important; }
  `;
  if (!style.parentNode) document.head.appendChild(style);
})();
    """.trimIndent()
}

private val CLEAR_MOBILE_FIT_CSS_JS = """
(function() {
  var s = document.getElementById('nyaaflow-mobile-fit-css');
  if (s) s.remove();
})();
""".trimIndent()

private fun buildMobileFitCssJs(isDark: Boolean, accentHex: String): String {
    val cardBg = if (isDark) "#15161E" else "#FFFFFF"
    val cardBorder = if (isDark) "#2A2D3D" else "#DCE2EE"
    val cardShadow = if (isDark) "none" else "0 2px 10px rgba(15,23,42,0.06)"
    val trustedBg = if (isDark) "#10241C" else "#ECFDF5"
    val trustedBorder = if (isDark) "#1E4434" else "#A7F3D0"
    val dangerBg = if (isDark) "#2A1317" else "#FEF2F2"
    val dangerBorder = if (isDark) "#4E222A" else "#FECACA"
    val pillBg = if (isDark) "#242736" else "#EAEEF6"
    val seedColor = if (isDark) "#34D399" else "#059669"
    val leechColor = if (isDark) "#F87171" else "#DC2626"
    val dateColor = if (isDark) "#A4A8BA" else "#475569"
    val onAccent = if (isDark) "#111113" else "#FFFFFF"
    val stageBg = if (isDark) "#242736" else "#EAEEF6"
    val stageText = if (isDark) "#F5F6FA" else "#0F172A"

    return """
(function() {
  var id = 'nyaaflow-mobile-fit-css';
  var style = document.getElementById(id) || document.createElement('style');
  style.id = id;
  style.innerHTML = `
    *, *::before, *::after { box-sizing: border-box !important; }
    nav.navbar { display: none !important; }
    html, body {
      width: 100% !important; max-width: 100vw !important; overflow-x: hidden !important;
      margin: 0 !important; padding-top: 8px !important; padding-bottom: 108px !important;
    }
    .container { width: 100% !important; max-width: 100% !important; padding-left: 10px !important; padding-right: 10px !important; background: transparent !important; }
    .row { margin-left: 0 !important; margin-right: 0 !important; }
    .row > [class*="col-"] { width: 100% !important; float: none !important; padding-left: 0 !important; padding-right: 0 !important; }
    img, svg, video, iframe { max-width: 100% !important; height: auto !important; border-radius: 10px !important; }
    pre, code { max-width: 100% !important; overflow-x: auto !important; white-space: pre-wrap !important; word-break: break-word !important; }
    .panel-body table { display: block !important; width: 100% !important; overflow-x: auto !important; }
    .panel-footer { display: flex !important; flex-wrap: wrap !important; gap: 8px !important; padding: 12px !important; }
    .panel-footer a, .panel-footer button {
      min-height: 38px !important; display: inline-flex !important; align-items: center !important;
      justify-content: center !important; padding: 6px 14px !important; border-radius: 999px !important; font-weight: 700 !important;
    }
    footer { padding: 14px 12px 24px 12px !important; text-align: center !important; font-size: 11px !important; opacity: 0.72 !important; }
    .table-responsive { border: 0 !important; margin-bottom: 12px !important; overflow: visible !important; }
    table.torrent-list, table.torrent-list tbody { display: block !important; width: 100% !important; background: transparent !important; border: 0 !important; }
    table.torrent-list thead { display: none !important; }
    table.torrent-list tbody tr {
      display: flex !important; flex-wrap: wrap !important; align-items: center !important;
      gap: 7px 8px !important; width: 100% !important; box-sizing: border-box !important;
      background-color: $cardBg !important; border: 1px solid $cardBorder !important; border-radius: 18px !important;
      box-shadow: $cardShadow !important; margin: 0 0 10px 0 !important; padding: 12px 13px !important;
    }
    table.torrent-list tbody tr.success { background-color: $trustedBg !important; border: 1px solid $trustedBorder !important; border-left: 4px solid #10B981 !important; }
    table.torrent-list tbody tr.danger { background-color: $dangerBg !important; border: 1px solid $dangerBorder !important; border-left: 4px solid #EF4444 !important; }
    table.torrent-list tbody tr > td {
      background: transparent !important; border: 0 !important; padding: 0 !important;
      display: inline-flex !important; align-items: center !important; width: auto !important;
    }
    table.torrent-list td.nf-ms-cell { order: 1 !important; margin-right: 2px !important; }
    table.torrent-list td.nf-cat-cell { order: 2 !important; }
    table.torrent-list td.nf-cat-cell img { width: 38px !important; height: auto !important; border-radius: 6px !important; }
    table.torrent-list td.nf-title-cell {
      order: 3 !important; flex: 1 1 100% !important; width: 100% !important;
      display: flex !important; flex-wrap: wrap !important; align-items: center !important; gap: 6px !important;
    }
    table.torrent-list td.nf-title-cell a[href*="/view/"] {
      white-space: normal !important; word-break: break-word !important;
      font-size: 13.5px !important; line-height: 1.4 !important; font-weight: 700 !important;
    }
    table.torrent-list td.nf-size-cell,
    table.torrent-list td.nf-seed-cell,
    table.torrent-list td.nf-leech-cell,
    table.torrent-list td.nf-done-cell,
    table.torrent-list td.nf-date-cell {
      order: 4 !important; font-size: 11px !important; font-weight: 700 !important;
      background-color: $pillBg !important; padding: 3px 9px !important; border-radius: 999px !important;
    }
    table.torrent-list td.nf-seed-cell { color: $seedColor !important; }
    table.torrent-list td.nf-seed-cell::before { content: "▲ "; }
    table.torrent-list td.nf-leech-cell { color: $leechColor !important; }
    table.torrent-list td.nf-leech-cell::before { content: "▼ "; }
    table.torrent-list td.nf-done-cell { display: none !important; }
    table.torrent-list td.nf-date-cell { color: $dateColor !important; font-weight: 500 !important; }
    table.torrent-list td.nf-links-cell {
      order: 5 !important; flex: 1 1 100% !important; width: 100% !important;
      display: flex !important; align-items: center !important; gap: 8px !important; margin-top: 4px !important;
    }
    .nf-quick-relay {
      display: inline-flex !important; align-items: center !important; justify-content: center !important;
      background: $accentHex !important; color: $onAccent !important; border: 0 !important;
      border-radius: 999px !important; padding: 7px 15px !important;
      font-size: 11.5px !important; font-weight: 800 !important; cursor: pointer !important;
    }
    .nf-quick-stage {
      display: inline-flex !important; align-items: center !important; justify-content: center !important;
      background: $stageBg !important; color: $stageText !important; border: 1px solid $cardBorder !important;
      border-radius: 999px !important; padding: 7px 13px !important;
      font-size: 11.5px !important; font-weight: 800 !important; cursor: pointer !important;
    }
    .torrent-file-list ul { padding-left: 16px !important; word-break: break-word !important; }
    #torrent-description, .panel-body { word-break: break-word !important; overflow-wrap: anywhere !important; }
  `;
  if (!style.parentNode) document.head.appendChild(style);
})();
    """.trimIndent()
}

private val UNCHECK_ALL_JS = """
(function() {
  document.querySelectorAll('input.nf-ms-cb, input.nf-ms-master').forEach(function(cb) { cb.checked = false; });
})();
""".trimIndent()

private val CLEAR_MULTISELECT_JS = """
(function() {
  document.querySelectorAll('.nf-ms-cell').forEach(function(el){ el.remove(); });
  if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate('[]');
})();
""".trimIndent()

private val INJECT_ROW_ACTIONS_ONLY_JS = """
(function() {
  var table = document.querySelector('table.torrent-list');
  if (!table) return;
  function extractRowData(row) {
    var links = Array.prototype.slice.call(row.querySelectorAll('td a'));
    var titleEl = links.filter(function(a){ return (a.getAttribute('href') || '').indexOf('/view/') !== -1 && (a.textContent || '').trim().length > 0; }).pop();
    var magEl = row.querySelector('a[href^="magnet:?"]');
    var torEl = row.querySelector('a[href*="/download/"][href$=".torrent"]');
    return {
      title: titleEl ? (titleEl.getAttribute('title') || titleEl.textContent.trim()) : 'Torrent',
      magnet: magEl ? magEl.href : '',
      torrent: torEl ? torEl.href : ''
    };
  }
  table.querySelectorAll('tbody tr').forEach(function(row) {
    var linksCell = row.querySelector('td.nf-links-cell') || Array.prototype.slice.call(row.querySelectorAll('td')).filter(function(td) {
      return td.querySelector('a[href^="magnet:?"], a[href*="/download/"]');
    })[0];
    if (!linksCell) return;
    if (!linksCell.querySelector('.nf-quick-relay')) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'nf-quick-relay';
      btn.textContent = '⚡ Relay';
      btn.addEventListener('click', function(e) {
        e.preventDefault(); e.stopPropagation();
        var d = extractRowData(row);
        if (window.NyaaFlowBridge && window.NyaaFlowBridge.onQuickRelay) {
          window.NyaaFlowBridge.onQuickRelay(d.title, d.magnet, d.torrent);
        }
      });
      linksCell.insertBefore(btn, linksCell.firstChild);
    }
    if (!linksCell.querySelector('.nf-quick-stage')) {
      var stageBtn = document.createElement('button');
      stageBtn.type = 'button';
      stageBtn.className = 'nf-quick-stage';
      stageBtn.textContent = '+ Stage';
      stageBtn.addEventListener('click', function(e) {
        e.preventDefault(); e.stopPropagation();
        var d = extractRowData(row);
        if (window.NyaaFlowBridge && window.NyaaFlowBridge.onQuickStage) {
          window.NyaaFlowBridge.onQuickStage(d.title, d.magnet, d.torrent);
        }
      });
      linksCell.appendChild(stageBtn);
    }
  });
})();
""".trimIndent()

private fun buildMultiSelectJs(accentHex: String): String = INJECT_ROW_ACTIONS_ONLY_JS + "\n" + """
(function() {
  var table = document.querySelector('table.torrent-list');
  if (!table) return;
  function extractRowData(row) {
    var links = Array.prototype.slice.call(row.querySelectorAll('td a'));
    var titleEl = links.filter(function(a){ return (a.getAttribute('href') || '').indexOf('/view/') !== -1 && (a.textContent || '').trim().length > 0; }).pop();
    var magEl = row.querySelector('a[href^="magnet:?"]');
    var torEl = row.querySelector('a[href*="/download/"][href$=".torrent"]');
    return {
      title: titleEl ? (titleEl.getAttribute('title') || titleEl.textContent.trim()) : 'Torrent',
      magnet: magEl ? magEl.href : '',
      torrent: torEl ? torEl.href : ''
    };
  }
  function notify() {
    var selected = [];
    table.querySelectorAll('tbody tr').forEach(function(row) {
      var cb = row.querySelector('input.nf-ms-cb');
      if (cb && cb.checked) selected.push(extractRowData(row));
    });
    if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate(JSON.stringify(selected));
  }

  var headRow = table.querySelector('thead tr');
  if (headRow && !headRow.querySelector('.nf-ms-cell')) {
    var th = document.createElement('th');
    th.className = 'nf-ms-cell text-center';
    th.style.width = '30px';
    var masterCb = document.createElement('input');
    masterCb.type = 'checkbox';
    masterCb.className = 'nf-ms-master';
    masterCb.title = 'Select all on page';
    masterCb.style.accentColor = '$accentHex';
    masterCb.style.transform = 'scale(1.2)';
    masterCb.addEventListener('change', function() {
      table.querySelectorAll('input.nf-ms-cb').forEach(function(cb) { cb.checked = masterCb.checked; });
      notify();
    });
    th.appendChild(masterCb);
    headRow.insertBefore(th, headRow.firstChild);
  }

  table.querySelectorAll('tbody tr').forEach(function(row) {
    if (!row.querySelector('.nf-ms-cell')) {
      var td = document.createElement('td');
      td.className = 'nf-ms-cell text-center';
      td.style.verticalAlign = 'middle';
      var cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.className = 'nf-ms-cb';
      cb.style.accentColor = '$accentHex';
      cb.style.transform = 'scale(1.25)';
      cb.addEventListener('change', notify);
      td.appendChild(cb);
      row.insertBefore(td, row.firstChild);
    }
  });
})();
""".trimIndent()
