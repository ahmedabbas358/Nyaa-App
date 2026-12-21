package com.aniflow.core.ui.settings

import android.content.Context
import com.aniflow.core.ui.theme.ThemeAccent
import com.aniflow.core.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FeedDisplayMode(val label: String) {
    PosterCards("Cards"),
    PosterGrid("Grid"),
    CompactList("Compact")
}

/**
 * Snapshot of persisted broker, mirror, appearance, feed style, updater, and server settings.
 */
data class BrokerSettingsSnapshot(
    val themeMode: ThemeMode = ThemeMode.Dark,
    val themeAccent: ThemeAccent = ThemeAccent.MidnightIndigo,
    val feedDisplayMode: FeedDisplayMode = FeedDisplayMode.PosterCards,
    val fetchAnimeArtwork: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val dismissedUpdateTag: String = "",
    val nyaaMirrorUrl: String = "https://nyaa.si/",
    val maxConcurrentRelays: Int = 3,
    val downloadDirectory: String = "Download/NyaaFlow",
    val preferredClientPackage: String = "",
    val autoSyncIntervalSeconds: Long = 120L,
    val wifiOnlySync: Boolean = true,
    val webPortalDarkCss: Boolean = true,
    val aria2RpcUrl: String = "",
    val aria2RpcSecret: String = "",
    val qbittorrentUrl: String = "",
    val qbittorrentUsername: String = "",
    val qbittorrentPassword: String = "",
    val batchChunkSize: Int = 25,
    val compactMagnetsForBatch: Boolean = true,
    val autoNextDelayMs: Long = 650L
)

/**
 * Thread-safe SharedPreferences-backed store shared across DI, UI screens, and WebView portal.
 */
class AppBrokerPreferences private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(loadSnapshot())
    val state: StateFlow<BrokerSettingsSnapshot> = _state.asStateFlow()

    val current: BrokerSettingsSnapshot
        get() = _state.value

    private fun loadSnapshot(): BrokerSettingsSnapshot {
        val themeStr = prefs.getString(KEY_THEME_MODE, ThemeMode.Dark.name) ?: ThemeMode.Dark.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.Dark)
        val accentStr = prefs.getString(KEY_THEME_ACCENT, ThemeAccent.ObsidianLime.name) ?: ThemeAccent.ObsidianLime.name
        val accent = runCatching { ThemeAccent.valueOf(accentStr) }.getOrDefault(ThemeAccent.ObsidianLime)
        val displayStr = prefs.getString(KEY_FEED_DISPLAY_MODE, FeedDisplayMode.PosterCards.name) ?: FeedDisplayMode.PosterCards.name
        val displayMode = runCatching { FeedDisplayMode.valueOf(displayStr) }.getOrDefault(FeedDisplayMode.PosterCards)
        val mirror = normalizeMirror(prefs.getString(KEY_NYAA_MIRROR, "https://nyaa.si/") ?: "https://nyaa.si/")
        return BrokerSettingsSnapshot(
            themeMode = theme,
            themeAccent = accent,
            feedDisplayMode = displayMode,
            fetchAnimeArtwork = prefs.getBoolean(KEY_FETCH_ARTWORK, true),
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            dismissedUpdateTag = prefs.getString(KEY_DISMISSED_UPDATE_TAG, "") ?: "",
            nyaaMirrorUrl = mirror,
            maxConcurrentRelays = prefs.getInt(KEY_MAX_CONCURRENT, 4).coerceIn(1, 8),
            downloadDirectory = prefs.getString(KEY_DOWNLOAD_DIR, "Download/NyaaFlow") ?: "Download/NyaaFlow",
            preferredClientPackage = prefs.getString(KEY_PREFERRED_CLIENT, "") ?: "",
            autoSyncIntervalSeconds = prefs.getLong(KEY_SYNC_INTERVAL_SEC, 120L).coerceAtLeast(30L),
            wifiOnlySync = prefs.getBoolean(KEY_WIFI_ONLY, true),
            webPortalDarkCss = prefs.getBoolean(KEY_WEB_DARK_CSS, true),
            aria2RpcUrl = prefs.getString(KEY_ARIA2_URL, "") ?: "",
            aria2RpcSecret = prefs.getString(KEY_ARIA2_SECRET, "") ?: "",
            qbittorrentUrl = prefs.getString(KEY_QBIT_URL, "") ?: "",
            qbittorrentUsername = prefs.getString(KEY_QBIT_USER, "") ?: "",
            qbittorrentPassword = prefs.getString(KEY_QBIT_PASS, "") ?: "",
            batchChunkSize = prefs.getInt(KEY_BATCH_CHUNK_SIZE, 25).let { if (it <= 0) 0 else it.coerceIn(5, 100) },
            compactMagnetsForBatch = prefs.getBoolean(KEY_COMPACT_MAGNETS_BATCH, true),
            autoNextDelayMs = prefs.getLong(KEY_AUTO_NEXT_DELAY_MS, 650L).coerceIn(300L, 2500L)
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setThemeAccent(accent: ThemeAccent) {
        prefs.edit().putString(KEY_THEME_ACCENT, accent.name).apply()
        _state.value = _state.value.copy(themeAccent = accent)
    }

    fun setFeedDisplayMode(mode: FeedDisplayMode) {
        prefs.edit().putString(KEY_FEED_DISPLAY_MODE, mode.name).apply()
        _state.value = _state.value.copy(feedDisplayMode = mode)
    }

    fun setFetchAnimeArtwork(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FETCH_ARTWORK, enabled).apply()
        _state.value = _state.value.copy(fetchAnimeArtwork = enabled)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
        _state.value = _state.value.copy(autoCheckUpdates = enabled)
    }

    fun setDismissedUpdateTag(tag: String) {
        val cleaned = tag.trim()
        prefs.edit().putString(KEY_DISMISSED_UPDATE_TAG, cleaned).apply()
        _state.value = _state.value.copy(dismissedUpdateTag = cleaned)
    }

    fun setNyaaMirror(url: String) {
        val normalized = normalizeMirror(url)
        prefs.edit().putString(KEY_NYAA_MIRROR, normalized).apply()
        _state.value = _state.value.copy(nyaaMirrorUrl = normalized)
    }

    fun setMaxConcurrentRelays(count: Int) {
        val clamped = count.coerceIn(1, 8)
        prefs.edit().putInt(KEY_MAX_CONCURRENT, clamped).apply()
        _state.value = _state.value.copy(maxConcurrentRelays = clamped)
    }

    fun setDownloadDirectory(path: String) {
        val cleaned = path.trim().ifBlank { "Download/NyaaFlow" }
        prefs.edit().putString(KEY_DOWNLOAD_DIR, cleaned).apply()
        _state.value = _state.value.copy(downloadDirectory = cleaned)
    }

    fun setPreferredClientPackage(packageName: String) {
        val cleaned = packageName.trim()
        prefs.edit().putString(KEY_PREFERRED_CLIENT, cleaned).apply()
        _state.value = _state.value.copy(preferredClientPackage = cleaned)
    }

    fun setAutoSyncIntervalSeconds(seconds: Long) {
        val clamped = seconds.coerceAtLeast(30L)
        prefs.edit().putLong(KEY_SYNC_INTERVAL_SEC, clamped).apply()
        _state.value = _state.value.copy(autoSyncIntervalSeconds = clamped)
    }

    fun setWifiOnlySync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _state.value = _state.value.copy(wifiOnlySync = enabled)
    }

    fun setWebPortalDarkCss(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEB_DARK_CSS, enabled).apply()
        _state.value = _state.value.copy(webPortalDarkCss = enabled)
    }

    fun setBatchChunkSize(size: Int) {
        val normalized = if (size <= 0) 0 else size.coerceIn(5, 100)
        prefs.edit().putInt(KEY_BATCH_CHUNK_SIZE, normalized).apply()
        _state.value = _state.value.copy(batchChunkSize = normalized)
    }

    fun setCompactMagnetsForBatch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT_MAGNETS_BATCH, enabled).apply()
        _state.value = _state.value.copy(compactMagnetsForBatch = enabled)
    }

    fun setAutoNextDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(300L, 2500L)
        prefs.edit().putLong(KEY_AUTO_NEXT_DELAY_MS, clamped).apply()
        _state.value = _state.value.copy(autoNextDelayMs = clamped)
    }

    fun setAria2Config(rpcUrl: String, secret: String) {
        val cleanUrl = rpcUrl.trim()
        val cleanSecret = secret.trim()
        prefs.edit()
            .putString(KEY_ARIA2_URL, cleanUrl)
            .putString(KEY_ARIA2_SECRET, cleanSecret)
            .apply()
        _state.value = _state.value.copy(aria2RpcUrl = cleanUrl, aria2RpcSecret = cleanSecret)
    }

    fun setQbittorrentConfig(baseUrl: String, username: String, password: String) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        prefs.edit()
            .putString(KEY_QBIT_URL, cleanUrl)
            .putString(KEY_QBIT_USER, username.trim())
            .putString(KEY_QBIT_PASS, password)
            .apply()
        _state.value = _state.value.copy(
            qbittorrentUrl = cleanUrl,
            qbittorrentUsername = username.trim(),
            qbittorrentPassword = password
        )
    }

    private fun normalizeMirror(raw: String): String {
        val trimmed = raw.trim().ifBlank { "https://nyaa.si/" }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }

    companion object {
        private const val PREFS_NAME = "nyaaflow_broker_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_THEME_ACCENT = "theme_accent"
        private const val KEY_FEED_DISPLAY_MODE = "feed_display_mode"
        private const val KEY_FETCH_ARTWORK = "fetch_anime_artwork"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_DISMISSED_UPDATE_TAG = "dismissed_update_tag"
        private const val KEY_NYAA_MIRROR = "nyaa_mirror"
        private const val KEY_MAX_CONCURRENT = "max_concurrent"
        private const val KEY_DOWNLOAD_DIR = "download_dir"
        private const val KEY_PREFERRED_CLIENT = "preferred_client_pkg"
        private const val KEY_SYNC_INTERVAL_SEC = "sync_interval_sec"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_WEB_DARK_CSS = "web_dark_css"
        private const val KEY_ARIA2_URL = "aria2_url"
        private const val KEY_ARIA2_SECRET = "aria2_secret"
        private const val KEY_QBIT_URL = "qbit_url"
        private const val KEY_QBIT_USER = "qbit_user"
        private const val KEY_QBIT_PASS = "qbit_pass"
        private const val KEY_BATCH_CHUNK_SIZE = "batch_chunk_size"
        private const val KEY_COMPACT_MAGNETS_BATCH = "compact_magnets_batch"
        private const val KEY_AUTO_NEXT_DELAY_MS = "auto_next_delay_ms"

        @Volatile
        private var instance: AppBrokerPreferences? = null

        fun getInstance(context: Context): AppBrokerPreferences {
            return instance ?: synchronized(this) {
                instance ?: AppBrokerPreferences(context).also { instance = it }
            }
        }
    }
}
