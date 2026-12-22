package com.aniflow.core.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aniflow.core.network.NyaaSessionCookieStore
import com.aniflow.core.ui.R
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.TorrentClientBridge
import org.json.JSONArray
import java.net.URLEncoder

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Selected row item captured directly from the live Nyaa HTML table via JS injection.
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
    fun onPreviewImage(url: String)
    fun onPreviewImageGallery(urls: List<String>, index: Int)
    fun onProgress(progress: Int)
    fun onFirstPaint()
    fun onTitle(title: String)
    fun onUrlChanged(url: String)
    fun onNavState(canBack: Boolean, canForward: Boolean)
    fun onInterceptLink(title: String, link: String, isTorrent: Boolean)
    fun onSyncComplete()
    fun onPageError(code: Int, message: String, failingUrl: String)
    fun onClearPageError()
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

    @JavascriptInterface
    fun onPreviewImage(url: String) {
        val clean = url.trim()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            pool.dispatchPreviewImage(clean)
        }
    }

    @JavascriptInterface
    fun onPreviewImageGallery(urlsJson: String, index: Int) {
        val urls = runCatching {
            val arr = JSONArray(urlsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val u = arr.optString(i).trim()
                    if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
                        add(u)
                    }
                }
            }
        }.getOrDefault(emptyList())
        if (urls.isNotEmpty()) {
            pool.dispatchPreviewImageGallery(urls, index.coerceIn(0, urls.lastIndex))
        }
    }
}

/**
 * Activity-scoped persistent WebView pool for Nyaa Live Portal.
 * Keeps DOM, scroll position, and DDoS-Guard clearance instant across tab switches without ghosting.
 */
@SuppressLint("SetJavaScriptEnabled")
object NyaaWebViewPool {
    private var retainedWebView: WebView? = null
    private var contextWrapper: MutableContextWrapper? = null
    private var callbacks: NyaaPortalCallbacks? = null

    var currentUrl: String = ""
        private set
    var pageTitle: String = "Nyaa Live Portal"
        private set
    var canGoBack: Boolean = false
        private set
    var canGoForward: Boolean = false
        private set
    var hasCommittedOnce: Boolean = false
        private set

    internal fun bindCallbacks(listener: NyaaPortalCallbacks) {
        callbacks = listener
    }

    internal fun unbindCallbacks(context: Context) {
        retainedWebView?.visibility = View.INVISIBLE
        callbacks = null
        contextWrapper?.let { wrapper ->
            val appCtx = context.applicationContext
            if (wrapper.baseContext !== appCtx) {
                wrapper.baseContext = appCtx
            }
        }
    }

    internal fun dispatchSelectionChanged(items: List<NyaaWebSelectedTorrent>) {
        retainedWebView?.post { callbacks?.onSelectionChanged(items) }
    }

    internal fun dispatchQuickRelay(item: NyaaWebSelectedTorrent) {
        retainedWebView?.post { callbacks?.onQuickRelay(item) }
    }

    internal fun dispatchQuickStage(item: NyaaWebSelectedTorrent) {
        retainedWebView?.post { callbacks?.onQuickStage(item) }
    }

    internal fun dispatchPreviewImage(url: String) {
        retainedWebView?.post { callbacks?.onPreviewImage(url) }
    }

    internal fun dispatchPreviewImageGallery(urls: List<String>, index: Int) {
        retainedWebView?.post { callbacks?.onPreviewImageGallery(urls, index) }
    }

    fun obtain(
        context: Context,
        targetUrl: String,
        forceNavigateUrl: String?,
        mobileFitEnabled: Boolean,
        backgroundArgb: Int
    ): WebView {
        val existing = retainedWebView
        if (existing != null) {
            contextWrapper?.let { wrapper ->
                if (wrapper.baseContext !== context) {
                    wrapper.baseContext = context
                }
            }
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.setBackgroundColor(backgroundArgb)
            existing.visibility = View.VISIBLE
            applyViewportMode(existing, mobileFitEnabled)
            if (!forceNavigateUrl.isNullOrBlank() && !forceNavigateUrl.equals(currentUrl, ignoreCase = true)) {
                existing.loadUrl(forceNavigateUrl)
            }
            return existing
        }

        val wrapper = MutableContextWrapper(context)
        contextWrapper = wrapper

        val wv = WebView(wrapper).apply {
            setBackgroundColor(backgroundArgb)
            visibility = View.VISIBLE
            isHorizontalScrollBarEnabled = !mobileFitEnabled
            val cookieMgr = CookieManager.getInstance()
            cookieMgr.setAcceptCookie(true)
            cookieMgr.setAcceptThirdPartyCookies(this, true)

            this.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                builtInZoomControls = true
                displayZoomControls = false
                textZoom = 100
                useWideViewPort = !mobileFitEnabled
                loadWithOverviewMode = !mobileFitEnabled
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = if (mobileFitEnabled) MOBILE_CHROME_UA else DESKTOP_CHROME_UA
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
                    callbacks?.onClearPageError()
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        callbacks?.onUrlChanged(url)
                    }
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    callbacks?.onNavState(canGoBack, canGoForward)
                    callbacks?.onProgress(12)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val failUrl = request.url?.toString().orEmpty().ifBlank { currentUrl }
                        val code = error?.errorCode ?: -1
                        val desc = error?.description?.toString().orEmpty().ifBlank { "Network error" }
                        callbacks?.onFirstPaint()
                        callbacks?.onPageError(code, desc, failUrl)
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    val statusCode = errorResponse?.statusCode ?: return
                    if (request?.isForMainFrame == true && statusCode >= 400) {
                        val failUrl = request.url?.toString().orEmpty().ifBlank { currentUrl }
                        val hint = when (statusCode) {
                            403, 503 -> "HTTP $statusCode — Site protection, anti-bot challenge, or mirror unavailable"
                            429 -> "HTTP 429 — Rate limited by mirror; try another mirror or wait"
                            404 -> "HTTP 404 — Page not found on this mirror"
                            else -> "HTTP $statusCode — Unable to load page"
                        }
                        callbacks?.onFirstPaint()
                        callbacks?.onPageError(statusCode, hint, failUrl)
                    }
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    hasCommittedOnce = true
                    callbacks?.onFirstPaint()
                    injectEnhancements(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    hasCommittedOnce = true
                    callbacks?.onFirstPaint()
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
                    val applyMulti = callbacks?.shouldApplyMultiSelect() != false
                    applyThemeAndMobileCss(
                        view = view,
                        isDark = isDark,
                        accentHex = accent,
                        applySkin = applySkin,
                        applyMobileFit = applyMobile,
                        applyMultiSelect = applyMulti
                    )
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
                    if (lower.startsWith("intent://") || (!lower.startsWith("http://") && !lower.startsWith("https://") && !lower.startsWith("about:"))) {
                        ExternalLinkDispatcher.openExternalUrl(context, url)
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
        applyMobileFit: Boolean,
        applyMultiSelect: Boolean
    ) {
        if (applySkin) {
            view.evaluateJavascript(buildAdaptiveThemeCssJs(isDark = isDark, accentHex = accentHex), null)
        } else {
            view.evaluateJavascript(CLEAR_DARK_CSS_JS, null)
        }
        val currentHost = runCatching { java.net.URI(view.url.orEmpty()).host.orEmpty().lowercase() }.getOrDefault("")
        val isNyaaHost = currentHost.isBlank() || currentHost.contains("nyaa")
        if (applyMobileFit && isNyaaHost) {
            view.evaluateJavascript(
                buildMobileFitCssJs(isDark = if (applySkin) isDark else false, accentHex = accentHex),
                null
            )
        } else {
            view.evaluateJavascript(CLEAR_MOBILE_FIT_CSS_JS, null)
        }
        if (isNyaaHost) {
            view.evaluateJavascript(
                buildDomEnhancerAndObserverJs(accentHex = accentHex, enableMultiSelect = applyMultiSelect),
                null
            )
        }
    }

    fun applyViewportMode(webView: WebView, mobileFitEnabled: Boolean) {
        webView.settings.apply {
            useWideViewPort = !mobileFitEnabled
            loadWithOverviewMode = !mobileFitEnabled
            textZoom = 100
            userAgentString = if (mobileFitEnabled) MOBILE_CHROME_UA else DESKTOP_CHROME_UA
        }
        webView.isHorizontalScrollBarEnabled = !mobileFitEnabled
        val viewportContent = if (mobileFitEnabled) {
            "width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes"
        } else {
            "width=1140, initial-scale=0.38, maximum-scale=3.0, user-scalable=yes"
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
        hasCommittedOnce = false
        if (wv != null) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.removeJavascriptInterface("NyaaFlowBridge") }
            runCatching { wv.stopLoading() }
            runCatching { wv.destroy() }
        }
    }
}

/**
 * Integrated Live Nyaa Mobile Browser & Batch Broker Portal (v3.0):
 * - Slim single-inset 52dp browser header + 36dp quick category strip (reclaims >75dp)
 * - True mobile layout viewport (`useWideViewPort = false`) -> zero horizontal overflow
 * - Instant MutationObserver styling overriding Bootstrap neon-green/red rows cleanly
 * - Tapping any description image opens native Pinch-to-Zoom Lightbox
 * - Zero WebView ghosting over sibling Compose tabs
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
        mutableStateOf(NyaaWebViewPool.pageTitle.ifBlank { "Nyaa Live Portal" })
    }
    var isEditingAddress by remember { mutableStateOf(false) }
    var addressInput by remember { mutableStateOf("") }

    var loadProgress by remember { mutableIntStateOf(if (NyaaWebViewPool.hasCommittedOnce) 100 else 10) }
    var isLoading by remember { mutableStateOf(!NyaaWebViewPool.hasCommittedOnce) }
    var firstPaintDone by remember { mutableStateOf(NyaaWebViewPool.hasCommittedOnce) }
    var canGoBack by remember { mutableStateOf(NyaaWebViewPool.canGoBack) }
    var canGoForward by remember { mutableStateOf(NyaaWebViewPool.canGoForward) }
    var multiSelectEnabled by remember { mutableStateOf(true) }
    var mobileCardsEnabled by remember { mutableStateOf(true) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var allPageSelected by remember { mutableStateOf(false) }

    val selectedWebItems = remember { mutableStateListOf<NyaaWebSelectedTorrent>() }
    var dispatchModalItems by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var dispatchModalTorrents by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var dispatchModalTitle by remember { mutableStateOf("Nyaa Web Selection") }
    var previewGallery by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastAppliedInitialUrl by remember { mutableStateOf(initialUrl) }
    var pageError by remember { mutableStateOf<Triple<Int, String, String>?>(null) }

    val callbackBridge = remember {
        object : NyaaPortalCallbacks {
            override fun onSelectionChanged(items: List<NyaaWebSelectedTorrent>) {
                selectedWebItems.clear()
                selectedWebItems.addAll(items)
                if (items.isEmpty()) allPageSelected = false
            }

            override fun onQuickRelay(item: NyaaWebSelectedTorrent) {
                val primaryLink = item.magnetUrl ?: item.torrentUrl ?: return
                dispatchModalTitle = item.title
                dispatchModalItems = listOf(item.title to primaryLink)
                dispatchModalTorrents = item.torrentUrl?.let { listOf(item.title to it) } ?: emptyList()
            }

            override fun onQuickStage(item: NyaaWebSelectedTorrent) {
                val rawLink = item.magnetUrl ?: item.torrentUrl ?: return
                val link = if (rawLink.startsWith("magnet:", ignoreCase = true)) {
                    rawLink
                } else {
                    TorrentClientBridge.resolveActiveMirrorUrl(context, rawLink)
                }
                onQuickStage?.invoke(item.title, link)
                Toast.makeText(context, "Staged: ${item.title.take(36)}", Toast.LENGTH_SHORT).show()
            }

            override fun onPreviewImage(url: String) {
                previewGallery = listOf(url) to 0
            }

            override fun onPreviewImageGallery(urls: List<String>, index: Int) {
                previewGallery = urls to index
            }

            override fun onProgress(progress: Int) {
                loadProgress = progress
                isLoading = progress in 1..99
            }

            override fun onFirstPaint() {
                firstPaintDone = true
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

            override fun onPageError(code: Int, message: String, failingUrl: String) {
                pageError = Triple(code, message, failingUrl)
            }

            override fun onClearPageError() {
                pageError = null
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

    LaunchedEffect(
        colors.isDark,
        colors.accentHex,
        brokerSettings.webPortalDarkCss,
        mobileCardsEnabled,
        multiSelectEnabled,
        webViewRef
    ) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.setBackgroundColor(colors.background.toArgb())
        NyaaWebViewPool.applyThemeAndMobileCss(
            view = wv,
            isDark = colors.isDark,
            accentHex = colors.accentHex,
            applySkin = brokerSettings.webPortalDarkCss,
            applyMobileFit = mobileCardsEnabled,
            applyMultiSelect = multiSelectEnabled
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            NyaaWebViewPool.unbindCallbacks(context)
        }
    }

    BackHandler(enabled = previewGallery != null || isEditingAddress || onClose != null || canGoBack) {
        when {
            previewGallery != null -> previewGallery = null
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

    val activeHost = remember(currentUrl, brokerSettings.nyaaMirrorUrl) {
        runCatching { java.net.URI(currentUrl).host }.getOrNull()
            ?: runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull()
            ?: "nyaa.si"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Slim Single-Inset Header Chrome
        Surface(
            color = colors.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                // Row 1 (52dp): Close/Badge + Back/Forward + Search/URL Pill + Reload + Overflow Menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    if (!isEditingAddress) {
                        if (onClose != null) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.primarySubtle)
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                            }
                        }

                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = if (canGoBack) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.goForward() },
                            enabled = canGoForward,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Forward",
                                tint = if (canGoForward) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (isEditingAddress) colors.primary else colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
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
                                Spacer(Modifier.width(6.dp))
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
                                            Text("Search Nyaa or URL…", fontSize = 12.sp, color = colors.textMuted, maxLines = 1)
                                        }
                                        innerTextField()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = submitAddressOrSearch, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Check, contentDescription = "Go", tint = colors.primary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { isEditingAddress = false; focusManager.clearFocus() },
                                    modifier = Modifier.size(26.dp)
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
                                    text = "${BidiFormatter.isolateLtr(activeHost)} • ${pageTitle.removeSuffix(" :: Nyaa").ifBlank { "Browse" }}",
                                    fontSize = 12.sp,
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
                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }

                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Portal Options", tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (mobileCardsEnabled) "✓ Mobile Cards Fit" else "Mobile Cards Fit") },
                                    leadingIcon = { Icon(Icons.Default.ViewAgenda, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        val next = !mobileCardsEnabled
                                        mobileCardsEnabled = next
                                        webViewRef?.let { wv ->
                                            NyaaWebViewPool.applyViewportMode(wv, next)
                                            NyaaWebViewPool.applyThemeAndMobileCss(
                                                view = wv,
                                                isDark = colors.isDark,
                                                accentHex = colors.accentHex,
                                                applySkin = brokerSettings.webPortalDarkCss,
                                                applyMobileFit = next,
                                                applyMultiSelect = multiSelectEnabled
                                            )
                                            wv.reload()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (brokerSettings.webPortalDarkCss) "✓ Adaptive Theme Skin" else "Adaptive Theme Skin") },
                                    leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        val next = !brokerSettings.webPortalDarkCss
                                        prefs.setWebPortalDarkCss(next)
                                        webViewRef?.let { wv ->
                                            NyaaWebViewPool.applyThemeAndMobileCss(
                                                view = wv,
                                                isDark = colors.isDark,
                                                accentHex = colors.accentHex,
                                                applySkin = next,
                                                applyMobileFit = mobileCardsEnabled,
                                                applyMultiSelect = multiSelectEnabled
                                            )
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (multiSelectEnabled) "✓ Multi-Select Checkboxes" else "Multi-Select Checkboxes") },
                                    leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        val next = !multiSelectEnabled
                                        multiSelectEnabled = next
                                        webViewRef?.evaluateJavascript(
                                            if (next) buildDomEnhancerAndObserverJs(colors.accentHex, true) else CLEAR_MULTISELECT_JS,
                                            null
                                        )
                                    }
                                )
                                HorizontalDivider()
                                listOf(
                                    "https://nyaa.si/",
                                    "https://nyaa.land/",
                                    "https://nyaa.net/",
                                    "https://nyaa.iss.one/"
                                ).forEach { mirror ->
                                    val host = mirror.removePrefix("https://").trimEnd('/')
                                    val isActive = brokerSettings.nyaaMirrorUrl.equals(mirror, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = { Text(if (isActive) "● $host" else host) },
                                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
                                        onClick = {
                                            overflowExpanded = false
                                            prefs.setNyaaMirror(mirror)
                                            currentUrl = mirror
                                            webViewRef?.loadUrl(mirror)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.portal_companion_sites),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.primary,
                                            fontSize = 11.5.sp
                                        )
                                    },
                                    enabled = false,
                                    onClick = {}
                                )
                                listOf(
                                    "AnimeTosho" to "https://animetosho.org/",
                                    "SeaDex (Best Releases)" to "https://releases.moe/",
                                    "SubDL (AR/EN Subtitles)" to "https://subdl.com/",
                                    "LiveChart.me" to "https://www.livechart.me/",
                                    "MyAnimeList" to "https://myanimelist.net/",
                                    "AniList" to "https://anilist.co/"
                                ).forEach { (siteName, siteUrl) ->
                                    DropdownMenuItem(
                                        text = { Text(siteName) },
                                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
                                        onClick = {
                                            overflowExpanded = false
                                            currentUrl = siteUrl
                                            webViewRef?.loadUrl(siteUrl)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Open in External Browser") },
                                    leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        ExternalLinkDispatcher.openExternalUrl(context, currentUrl, pageTitle)
                                    }
                                )
                            }
                        }
                    }
                }

                // Row 2 (36dp): Quick Filter Chips + Select Page toggle
                val activeBaseMirror = brokerSettings.nyaaMirrorUrl.trimEnd('/')
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (multiSelectEnabled) {
                        item(key = "portal_select_all_page") {
                            Surface(
                                color = if (allPageSelected) colors.primary else colors.primarySubtle,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable {
                                    val target = !allPageSelected
                                    allPageSelected = target
                                    webViewRef?.evaluateJavascript(
                                        if (target) CHECK_ALL_JS else UNCHECK_ALL_JS,
                                        null
                                    )
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        Icons.Default.SelectAll,
                                        contentDescription = null,
                                        tint = if (allPageSelected) colors.onPrimary else colors.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (allPageSelected) stringResource(R.string.portal_unselect) else stringResource(R.string.portal_select_page),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (allPageSelected) colors.onPrimary else colors.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    item(key = "portal_scroll_top") {
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.clickable {
                                webViewRef?.evaluateJavascript("window.scrollTo({top: 0, behavior: 'smooth'});", null)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Scroll to top",
                                tint = colors.primary,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .size(14.dp)
                            )
                        }
                    }

                    val quickRoutes = listOf(
                        "All Anime" to "$activeBaseMirror/?f=0&c=1_0",
                        "Eng-Sub" to "$activeBaseMirror/?f=0&c=1_2",
                        "Trusted" to "$activeBaseMirror/?f=2&c=1_2",
                        "Batches" to "$activeBaseMirror/?f=0&c=1_2&q=Batch",
                        "Top Seeded" to "$activeBaseMirror/?f=0&c=1_0&s=seeders&o=desc",
                        "Raw" to "$activeBaseMirror/?f=0&c=1_4"
                    )
                    quickRoutes.forEach { (label, target) ->
                        item(key = "portal_quick_$label") {
                            val activeRoute = currentUrl.equals(target, ignoreCase = true)
                            Surface(
                                color = if (activeRoute) colors.primary else colors.surfaceVariant,
                                shape = RoundedCornerShape(50),
                                border = if (activeRoute) null else BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable {
                                    allPageSelected = false
                                    currentUrl = target
                                    webViewRef?.loadUrl(target)
                                }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (activeRoute) colors.onPrimary else colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = colors.primary,
                trackColor = colors.surfaceVariant
            )
        }

        // WebView takes exact bounded region between Header and Bottom Nav Bar
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.background)
        ) {
            AndroidView(
                factory = { ctx ->
                    NyaaWebViewPool.obtain(
                        context = ctx,
                        targetUrl = defaultMirrorUrl,
                        forceNavigateUrl = initialUrl?.takeIf { it.isNotBlank() },
                        mobileFitEnabled = mobileCardsEnabled,
                        backgroundArgb = colors.background.toArgb()
                    ).also { obtained ->
                        webViewRef = obtained
                    }
                },
                update = { wv ->
                    wv.visibility = View.VISIBLE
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

            // Skeleton overlay until first frame paints (prevents dead black flash)
            if (!firstPaintDone) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                ) {
                    AniSkeletonList(count = 6)
                }
            }

            // Native Error / Anti-Bot / Frame-Block Recovery Overlay
            pageError?.let { (errCode, errMessage, failUrl) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background.copy(alpha = 0.96f))
                        .padding(20.dp)
                ) {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Page Unavailable ($errCode)",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = errMessage,
                                fontSize = 12.5.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                text = BidiFormatter.isolateLtr(failUrl),
                                fontSize = 10.5.sp,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        pageError = null
                                        webViewRef?.reload()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clickable {
                                            ExternalLinkDispatcher.openExternalUrl(context, failUrl, pageTitle)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Browser", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    }
                                }
                            }
                            Text(
                                text = "Switch Mirror",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                listOf(
                                    "https://nyaa.si/",
                                    "https://nyaa.land/",
                                    "https://nyaa.net/",
                                    "https://nyaa.iss.one/"
                                ).forEach { mirror ->
                                    item(key = "err_mirror_$mirror") {
                                        val host = mirror.removePrefix("https://").trimEnd('/')
                                        Surface(
                                            color = colors.primarySubtle,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.clickable {
                                                pageError = null
                                                prefs.setNyaaMirror(mirror)
                                                currentUrl = mirror
                                                webViewRef?.loadUrl(mirror)
                                            }
                                        ) {
                                            Text(
                                                text = BidiFormatter.isolateLtr(host),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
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

        // Docked Multi-Select Action Tray (zero overlap with content or bottom bar!)
        AnimatedVisibility(visible = selectedWebItems.isNotEmpty()) {
            Surface(
                color = colors.surfaceElevated,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = colors.primary.copy(alpha = 0.45f), thickness = 1.dp)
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
                                    allPageSelected = false
                                    selectedWebItems.clear()
                                    webViewRef?.evaluateJavascript(UNCHECK_ALL_JS, null)
                                },
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceVariant)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear Selection", tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${selectedWebItems.size} selected",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onStageBatch != null) {
                                Surface(
                                    color = colors.primarySubtle,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clickable {
                                            val items = selectedWebItems.mapNotNull { item ->
                                                val rawLink = item.magnetUrl ?: item.torrentUrl ?: return@mapNotNull null
                                                val link = if (rawLink.startsWith("magnet:", ignoreCase = true)) {
                                                    rawLink
                                                } else {
                                                    TorrentClientBridge.resolveActiveMirrorUrl(context, rawLink)
                                                }
                                                item.title to link
                                            }
                                            if (items.isNotEmpty()) {
                                                onStageBatch(items)
                                            }
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Stage", tint = colors.primary, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stage", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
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
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.portal_relay_all), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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

    previewGallery?.let { (urls, startIdx) ->
        ImageGalleryLightboxDialog(
            imageUrls = urls,
            initialIndex = startIdx,
            title = pageTitle.removeSuffix(" :: Nyaa").ifBlank { "Image Preview" },
            subtitle = if (urls.size > 1) "Swipe to browse • Pinch or double-tap to zoom" else "Pinch or double-tap to zoom",
            onDismiss = { previewGallery = null }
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

private val CLEAR_DARK_CSS_JS = """
(function() {
  var s = document.getElementById('nyaaflow-obsidian-css');
  if (s) s.remove();
})();
""".trimIndent()

private fun buildAdaptiveThemeCssJs(isDark: Boolean, accentHex: String): String {
    val bg = if (isDark) "#0A0C12" else "#F5F7FB"
    val surface = if (isDark) "#12151F" else "#FFFFFF"
    val surfaceAlt = if (isDark) "#181C2A" else "#F0F4FA"
    val variant = if (isDark) "#202536" else "#E6ECF5"
    val border = if (isDark) "#293047" else "#D4DDEA"
    val textPrimary = if (isDark) "#F5F7FC" else "#0F172A"
    val textSecondary = if (isDark) "#A7ADC0" else "#475569"
    val trustedBg = if (isDark) "#0F261D" else "#ECFDF5"
    val trustedBorder = if (isDark) "#1D4A37" else "#A7F3D0"
    val trustedText = if (isDark) "#A7F3D0" else "#065F46"
    val dangerBg = if (isDark) "#2B1419" else "#FEF2F2"
    val dangerBorder = if (isDark) "#57232E" else "#FECACA"
    val dangerText = if (isDark) "#FECACA" else "#991B1B"
    val onAccent = if (isDark) "#111113" else "#FFFFFF"
    val linkTint = if (isDark) "#C4B5FD" else "#4338CA"

    return """
(function() {
  var id = 'nyaaflow-obsidian-css';
  var style = document.getElementById(id) || document.createElement('style');
  style.id = id;
  style.textContent = `
    html, body { background-color: $bg !important; color: $textPrimary !important; }
    .navbar, .navbar-default, .navbar-inverse, footer { background-color: $surface !important; border-color: $border !important; color: $textPrimary !important; }
    .navbar-inverse .navbar-brand, .navbar-inverse .navbar-nav > li > a { color: $textPrimary !important; }
    .dropdown-menu { background-color: $surfaceAlt !important; border: 1px solid $border !important; }
    .dropdown-menu > li > a { color: $textPrimary !important; }
    .dropdown-menu > li > a:hover, .dropdown-menu > li > a:focus { background-color: $variant !important; color: $accentHex !important; }
    .container, .panel, .panel-default, .panel-body, .panel-footer, .well {
      background-color: $surface !important; color: $textPrimary !important; border-color: $border !important; border-radius: 16px !important;
    }
    .panel-default > .panel-heading { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; border-radius: 14px 14px 0 0 !important; }
    .panel-success { border-color: $trustedBorder !important; }
    .panel-success > .panel-heading { background-color: $trustedBg !important; color: $trustedText !important; border-color: $trustedBorder !important; }
    .panel-danger { border-color: $dangerBorder !important; }
    .panel-danger > .panel-heading { background-color: $dangerBg !important; color: $dangerText !important; border-color: $dangerBorder !important; }
    .table, table.torrent-list { background-color: $surface !important; color: $textPrimary !important; border-color: $border !important; }
    .table > thead > tr > th { background-color: $surfaceAlt !important; color: $textSecondary !important; border-color: $border !important; }
    .table > tbody > tr > td,
    .table-striped > tbody > tr > td,
    .table-striped > tbody > tr:nth-of-type(odd) > td,
    .table-hover > tbody > tr:hover > td {
      background-color: $surface !important; color: $textPrimary !important; border-color: $border !important;
    }
    /* High-specificity override for Nyaa Bootstrap neon-green Trusted & bright-red Remake rows */
    table.torrent-list > tbody > tr.success,
    table.torrent-list > tbody > tr.success > td,
    .table-striped > tbody > tr.success:nth-of-type(odd) > td,
    .table-hover > tbody > tr.success:hover > td,
    tr.success > td {
      background-color: $trustedBg !important; color: $textPrimary !important; border-color: $trustedBorder !important;
    }
    table.torrent-list > tbody > tr.danger,
    table.torrent-list > tbody > tr.danger > td,
    .table-striped > tbody > tr.danger:nth-of-type(odd) > td,
    .table-hover > tbody > tr.danger:hover > td,
    tr.danger > td {
      background-color: $dangerBg !important; color: $textPrimary !important; border-color: $dangerBorder !important;
    }
    table.torrent-list > tbody > tr.default,
    table.torrent-list > tbody > tr.default > td,
    .table-striped > tbody > tr.default:nth-of-type(odd) > td {
      background-color: $surface !important; color: $textPrimary !important; border-color: $border !important;
    }
    .table > tbody > tr > td a[href*="/view/"],
    .table > tbody > tr > td a[href*="/view/"]:visited { color: $textPrimary !important; font-weight: 700 !important; }
    table.torrent-list > tbody > tr.success > td a[href*="/view/"],
    table.torrent-list > tbody > tr.success > td a[href*="/view/"]:visited { color: $trustedText !important; }
    table.torrent-list > tbody > tr.danger > td a[href*="/view/"],
    table.torrent-list > tbody > tr.danger > td a[href*="/view/"]:visited { color: $dangerText !important; }
    a { color: $linkTint !important; }
    .table > tbody > tr > td a[href^="magnet:"], .table > tbody > tr > td a[href*="/download/"] { color: $accentHex !important; }
    a.comments {
      background-color: $variant !important; color: $accentHex !important;
      padding: 2px 7px !important; border-radius: 999px !important; font-weight: 700 !important; font-size: 11px !important;
    }
    .pagination { display: flex !important; flex-wrap: wrap !important; justify-content: center !important; gap: 6px !important; padding: 8px 0 !important; }
    .pagination > li > a, .pagination > li > span {
      background-color: $surface !important; border: 1px solid $border !important; color: $textPrimary !important;
      border-radius: 999px !important; min-width: 36px !important; min-height: 36px !important;
      display: inline-flex !important; align-items: center !important; justify-content: center !important; padding: 4px 11px !important;
    }
    .pagination > .active > a { background-color: $accentHex !important; border-color: $accentHex !important; color: $onAccent !important; font-weight: 800 !important; }
    input, select, textarea, .form-control, .btn-default { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; }
    .btn-primary { background-color: $accentHex !important; border-color: $accentHex !important; color: $onAccent !important; font-weight: 700 !important; }
    kbd, code, pre { background-color: $variant !important; color: $textPrimary !important; border-color: $border !important; }
    #torrent-description img, .panel-body img {
      display: block !important; max-width: 100% !important; width: auto !important; height: auto !important;
      object-fit: contain !important; border-radius: 12px !important; margin: 8px auto !important; cursor: zoom-in !important;
    }
  `;
  if (!style.parentNode && (document.head || document.documentElement)) {
    (document.head || document.documentElement).appendChild(style);
  }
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
    val cardBg = if (isDark) "#12151F" else "#FFFFFF"
    val cardBorder = if (isDark) "#293047" else "#D4DDEA"
    val cardShadow = if (isDark) "none" else "0 2px 8px rgba(15,23,42,0.05)"
    val trustedBg = if (isDark) "#0F261D" else "#ECFDF5"
    val trustedBorder = if (isDark) "#1D4A37" else "#A7F3D0"
    val dangerBg = if (isDark) "#2B1419" else "#FEF2F2"
    val dangerBorder = if (isDark) "#57232E" else "#FECACA"
    val pillBg = if (isDark) "#202536" else "#E6ECF5"
    val seedColor = if (isDark) "#34D399" else "#059669"
    val leechColor = if (isDark) "#F87171" else "#DC2626"
    val dateColor = if (isDark) "#A7ADC0" else "#475569"
    val onAccent = if (isDark) "#111113" else "#FFFFFF"
    val stageText = if (isDark) "#F5F7FC" else "#0F172A"

    return """
(function() {
  var id = 'nyaaflow-mobile-fit-css';
  var style = document.getElementById(id) || document.createElement('style');
  style.id = id;
  style.textContent = `
    *, *::before, *::after { box-sizing: border-box !important; }
    nav.navbar { display: none !important; }
    html, body {
      width: 100% !important; max-width: 100% !important; overflow-x: hidden !important;
      overscroll-behavior-x: none !important; touch-action: pan-y pinch-zoom !important;
      margin: 0 !important; padding: 6px 0 20px 0 !important; -webkit-text-size-adjust: 100% !important;
    }
    .container { width: 100% !important; max-width: 100% !important; padding: 0 10px !important; margin: 0 !important; background: transparent !important; }
    .row { margin: 0 !important; }
    .row > [class*="col-"] { width: 100% !important; float: none !important; padding: 0 !important; margin-bottom: 6px !important; }
    .panel-body .row > .col-md-1, .panel-body .row > .col-md-5 {
      width: auto !important; display: inline-block !important; margin-right: 6px !important;
    }
    svg, video, iframe { max-width: 100% !important; height: auto !important; border-radius: 10px !important; }
    #torrent-description img, .panel-body img {
      display: block !important; max-width: 100% !important; max-height: 460px !important; width: auto !important; height: auto !important;
      object-fit: contain !important; border-radius: 12px !important; margin: 8px auto !important;
    }
    pre, code { max-width: 100% !important; overflow-x: auto !important; white-space: pre-wrap !important; word-break: break-word !important; }
    .panel-body table { display: block !important; width: 100% !important; overflow-x: auto !important; }
    .panel-footer { display: flex !important; flex-wrap: wrap !important; gap: 8px !important; padding: 12px !important; }
    .panel-footer a, .panel-footer button {
      min-height: 38px !important; display: inline-flex !important; align-items: center !important;
      justify-content: center !important; padding: 6px 14px !important; border-radius: 999px !important; font-weight: 700 !important;
    }
    footer { padding: 14px 12px 18px 12px !important; text-align: center !important; font-size: 11px !important; opacity: 0.72 !important; }
    .table-responsive { border: 0 !important; margin-bottom: 8px !important; overflow: visible !important; }
    table.torrent-list, table.torrent-list tbody { display: block !important; width: 100% !important; background: transparent !important; border: 0 !important; }
    table.torrent-list thead { display: none !important; }
    table.torrent-list tbody tr {
      display: flex !important; flex-wrap: wrap !important; align-items: center !important;
      gap: 6px 7px !important; width: 100% !important;
      background-color: $cardBg !important; border: 1px solid $cardBorder !important; border-radius: 16px !important;
      box-shadow: $cardShadow !important; margin: 0 0 9px 0 !important; padding: 11px 12px !important;
    }
    table.torrent-list tbody tr.success {
      background-color: $trustedBg !important; border: 1px solid $trustedBorder !important; border-left: 4px solid #10B981 !important;
    }
    table.torrent-list tbody tr.danger {
      background-color: $dangerBg !important; border: 1px solid $dangerBorder !important; border-left: 4px solid #EF4444 !important;
    }
    table.torrent-list tbody tr > td {
      background: transparent !important; border: 0 !important; padding: 0 !important;
      display: inline-flex !important; align-items: center !important; width: auto !important;
    }
    table.torrent-list td.nf-ms-cell { order: 1 !important; margin-right: 2px !important; }
    table.torrent-list td.nf-cat-cell { order: 2 !important; }
    table.torrent-list td.nf-cat-cell img {
      width: 44px !important; height: 16px !important; object-fit: contain !important; border-radius: 4px !important; display: block !important;
    }
    table.torrent-list td.nf-title-cell {
      order: 3 !important; flex: 1 1 100% !important; width: 100% !important;
      display: flex !important; flex-wrap: wrap !important; align-items: center !important; gap: 5px !important;
    }
    table.torrent-list td.nf-title-cell a[href*="/view/"] {
      white-space: normal !important; word-break: break-word !important;
      font-size: 13.5px !important; line-height: 1.4 !important; font-weight: 700 !important; text-decoration: none !important;
    }
    table.torrent-list td.nf-size-cell,
    table.torrent-list td.nf-seed-cell,
    table.torrent-list td.nf-leech-cell,
    table.torrent-list td.nf-done-cell,
    table.torrent-list td.nf-date-cell {
      order: 4 !important; font-size: 10.5px !important; font-weight: 700 !important;
      background-color: $pillBg !important; padding: 3px 8px !important; border-radius: 999px !important;
    }
    table.torrent-list td.nf-seed-cell { color: $seedColor !important; }
    table.torrent-list td.nf-seed-cell::before { content: "▲ "; }
    table.torrent-list td.nf-leech-cell { color: $leechColor !important; }
    table.torrent-list td.nf-leech-cell::before { content: "▼ "; }
    table.torrent-list td.nf-done-cell { display: none !important; }
    table.torrent-list td.nf-date-cell { color: $dateColor !important; font-weight: 500 !important; }
    table.torrent-list td.nf-links-cell {
      order: 5 !important; flex: 1 1 100% !important; width: 100% !important;
      display: flex !important; align-items: center !important; gap: 8px !important; margin-top: 3px !important;
    }
    .nf-quick-relay {
      display: inline-flex !important; align-items: center !important; justify-content: center !important;
      background: $accentHex !important; color: $onAccent !important; border: 0 !important;
      border-radius: 999px !important; padding: 6px 14px !important;
      font-size: 11.5px !important; font-weight: 800 !important; cursor: pointer !important;
    }
    .nf-quick-stage {
      display: inline-flex !important; align-items: center !important; justify-content: center !important;
      background: $pillBg !important; color: $stageText !important; border: 1px solid $cardBorder !important;
      border-radius: 999px !important; padding: 6px 12px !important;
      font-size: 11.5px !important; font-weight: 800 !important; cursor: pointer !important;
    }
    .torrent-file-list ul { padding-left: 16px !important; word-break: break-word !important; }
    #torrent-description, .panel-body { word-break: break-word !important; overflow-wrap: anywhere !important; }
  `;
  if (!style.parentNode && (document.head || document.documentElement)) {
    (document.head || document.documentElement).appendChild(style);
  }
})();
    """.trimIndent()
}

private val CHECK_ALL_JS = """
(function() {
  var cbs = document.querySelectorAll('input.nf-ms-cb');
  cbs.forEach(function(cb) { cb.checked = true; });
  var master = document.querySelector('input.nf-ms-master');
  if (master) master.checked = true;
  if (window.__nfNotifySelect) window.__nfNotifySelect();
})();
""".trimIndent()

private val UNCHECK_ALL_JS = """
(function() {
  document.querySelectorAll('input.nf-ms-cb, input.nf-ms-master').forEach(function(cb) { cb.checked = false; });
  if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate('[]');
})();
""".trimIndent()

private val CLEAR_MULTISELECT_JS = """
(function() {
  document.querySelectorAll('.nf-ms-cell').forEach(function(el){ el.remove(); });
  if (window.NyaaFlowBridge) window.NyaaFlowBridge.onMultiSelectUpdate('[]');
})();
""".trimIndent()

private fun buildDomEnhancerAndObserverJs(accentHex: String, enableMultiSelect: Boolean): String = """
(function() {
  window.__nfAccent = '$accentHex';
  window.__nfMulti = $enableMultiSelect;

  function extractRowData(row) {
    var links = Array.prototype.slice.call(row.querySelectorAll('td a'));
    var titleEl = links.filter(function(a){
      return (a.getAttribute('href') || '').indexOf('/view/') !== -1 && (a.textContent || '').trim().length > 0;
    }).pop();
    var magEl = row.querySelector('a[href^="magnet:?"]');
    var torEl = row.querySelector('a[href*="/download/"][href$=".torrent"]');
    return {
      title: titleEl ? (titleEl.getAttribute('title') || titleEl.textContent.trim()) : 'Torrent',
      magnet: magEl ? magEl.href : '',
      torrent: torEl ? torEl.href : ''
    };
  }

  function notifySelect() {
    var table = document.querySelector('table.torrent-list');
    if (!table || !window.NyaaFlowBridge) return;
    var selected = [];
    table.querySelectorAll('tbody tr').forEach(function(row) {
      var cb = row.querySelector('input.nf-ms-cb');
      if (cb && cb.checked) selected.push(extractRowData(row));
    });
    window.NyaaFlowBridge.onMultiSelectUpdate(JSON.stringify(selected));
  }
  window.__nfNotifySelect = notifySelect;

  function bindImageZoom() {
    var imgs = Array.prototype.slice.call(document.querySelectorAll('#torrent-description img, .panel-body img'));
    var galleryUrls = [];
    imgs.forEach(function(img) {
      var dataSrc = img.getAttribute('data-src') || img.getAttribute('data-original') || '';
      if ((!img.getAttribute('src') || img.getAttribute('src') === '') && dataSrc) {
        img.setAttribute('src', dataSrc);
      }
      var src = img.currentSrc || img.src || dataSrc || '';
      var lower = src.toLowerCase();
      if (src && lower.indexOf('http') === 0 && lower.indexOf('shields.io') === -1 && lower.indexOf('.svg') === -1 && lower.indexOf('favicon') === -1) {
        if (galleryUrls.indexOf(src) === -1) galleryUrls.push(src);
      }
    });
    imgs.forEach(function(img) {
      var dataSrc = img.getAttribute('data-src') || img.getAttribute('data-original') || '';
      img.style.maxWidth = '100%';
      img.style.maxHeight = '460px';
      img.style.height = 'auto';
      img.style.objectFit = 'contain';
      if (img.dataset.nfZoomBound === '1') return;
      img.dataset.nfZoomBound = '1';
      var openPreview = function(e) {
        var src = img.currentSrc || img.src || dataSrc || '';
        if (!src || !window.NyaaFlowBridge) return;
        e.preventDefault();
        e.stopPropagation();
        var idx = Math.max(0, galleryUrls.indexOf(src));
        if (galleryUrls.length > 0 && window.NyaaFlowBridge.onPreviewImageGallery) {
          window.NyaaFlowBridge.onPreviewImageGallery(JSON.stringify(galleryUrls), idx);
        } else if (window.NyaaFlowBridge.onPreviewImage) {
          window.NyaaFlowBridge.onPreviewImage(src);
        }
      };
      img.addEventListener('click', openPreview);
      var parentAnchor = img.closest ? img.closest('a') : null;
      if (parentAnchor && parentAnchor.dataset.nfZoomAnchor !== '1') {
        parentAnchor.dataset.nfZoomAnchor = '1';
        parentAnchor.addEventListener('click', function(e) {
          var href = (parentAnchor.getAttribute('href') || '').toLowerCase();
          if (href.indexOf('magnet:') === 0 || href.indexOf('/download/') !== -1) return;
          openPreview(e);
        });
      }
    });
  }

  function enhanceDom() {
    bindImageZoom();
    var table = document.querySelector('table.torrent-list');
    if (!table) return;

    if (window.__nfMulti) {
      var headRow = table.querySelector('thead tr');
      if (headRow && !headRow.querySelector('.nf-ms-cell')) {
        var th = document.createElement('th');
        th.className = 'nf-ms-cell text-center';
        th.style.width = '30px';
        var masterCb = document.createElement('input');
        masterCb.type = 'checkbox';
        masterCb.className = 'nf-ms-master';
        masterCb.style.accentColor = window.__nfAccent;
        masterCb.style.transform = 'scale(1.2)';
        masterCb.addEventListener('change', function() {
          table.querySelectorAll('input.nf-ms-cb').forEach(function(cb) { cb.checked = masterCb.checked; });
          notifySelect();
        });
        th.appendChild(masterCb);
        headRow.insertBefore(th, headRow.firstChild);
      }
    }

    table.querySelectorAll('tbody tr').forEach(function(row) {
      var orig = Array.prototype.slice.call(row.querySelectorAll('td:not(.nf-ms-cell)'));
      // Semantic cell detection first (handles /user/ & mirror table variations)
      var titleCell = orig.find(function(td) { return !!td.querySelector('a[href*="/view/"]'); });
      var linksCellSem = orig.find(function(td) {
        return !!td.querySelector('a[href^="magnet:"], a[href*="/download/"]');
      });
      var catCell = orig.find(function(td) {
        return td !== titleCell && td !== linksCellSem && !!td.querySelector('img, a[href*="?c="], a[href*="&c="]');
      });

      if (catCell) catCell.classList.add('nf-cat-cell');
      if (titleCell) titleCell.classList.add('nf-title-cell');
      if (linksCellSem) linksCellSem.classList.add('nf-links-cell');

      if (orig.length >= 8) {
        if (!catCell) orig[0].classList.add('nf-cat-cell');
        if (!titleCell) orig[1].classList.add('nf-title-cell');
        if (!linksCellSem) orig[2].classList.add('nf-links-cell');
        orig[3].classList.add('nf-size-cell');
        orig[4].classList.add('nf-date-cell');
        orig[5].classList.add('nf-seed-cell');
        orig[6].classList.add('nf-leech-cell');
        orig[7].classList.add('nf-done-cell');
      }

      if (window.__nfMulti && !row.querySelector('.nf-ms-cell')) {
        var td = document.createElement('td');
        td.className = 'nf-ms-cell text-center';
        td.style.verticalAlign = 'middle';
        var cb = document.createElement('input');
        cb.type = 'checkbox';
        cb.className = 'nf-ms-cb';
        cb.style.accentColor = window.__nfAccent;
        cb.style.transform = 'scale(1.25)';
        cb.addEventListener('change', notifySelect);
        td.appendChild(cb);
        row.insertBefore(td, row.firstChild);
      }

      var linksCell = row.querySelector('td.nf-links-cell') || orig[2];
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
  }

  enhanceDom();
  if (!window.__nfObserverInstalled && window.MutationObserver && document.documentElement) {
    window.__nfObserverInstalled = true;
    var scheduled = false;
    var mo = new MutationObserver(function() {
      if (scheduled) return;
      scheduled = true;
      (window.requestAnimationFrame || setTimeout)(function() {
        scheduled = false;
        enhanceDom();
      }, 16);
    });
    mo.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
""".trimIndent()
