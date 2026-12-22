package com.aniflow.core.ui.settings

import android.content.Context
import com.aniflow.core.ui.security.SecureCredentialVault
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
 * Sensitive credentials (MAL tokens, qBittorrent password, Aria2 secret) are encrypted at rest
 * via Android Keystore AES-256-GCM (`SecureCredentialVault`).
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
    val autoNextDelayMs: Long = 650L,
    val malClientId: String = "",
    val malUsername: String = "",
    val malAccessToken: String = "",
    val malRefreshToken: String = "",
    val malTokenExpiresAtMs: Long = 0L,
    val malAutoSync: Boolean = true,
    val malConflictPolicy: String = "latest_wins",
    val malLastSyncedAtMs: Long = 0L,
    val malPendingVerifier: String = "",
    val malPendingState: String = "",
    val torrServeUrl: String = "",
    val remoteMediaBaseUrl: String = "",
    val qbitSequentialByDefault: Boolean = true,
    val autoMarkWatchedOnComplete: Boolean = true,
    val confirmBeforeMalSync: Boolean = true,
    val minReleaseMatchConfidence: String = "HIGH_CONFIDENCE",
    val nyaaProviderEnabled: Boolean = true,
    val nyaaHideRemakes: Boolean = false,
    val nyaaTrustedOnly: Boolean = false,
    val preferredAudioLanguage: String = "ja",
    val preferredSubtitleLanguage: String = "ar",
    val subtitleFontSizeSp: Float = 18f,
    val subtitleShowBackground: Boolean = true,
    val subtitleColorHex: Long = 0xFFFFFFFFL,
    val autoNextEpisode: Boolean = true,
    val homeDefaultTab: Int = 0,
    val searchDefaultTab: Int = 0,
    val autoSkipIntroOutro: Boolean = false,
    val clipboardLinkDetectorEnabled: Boolean = true,
    val hideFillerEpisodesDefault: Boolean = false,
    val anilistClientId: String = "",
    val anilistUsername: String = "",
    val anilistAccessToken: String = "",
    val anilistAutoSync: Boolean = true,
    val transmissionUrl: String = "",
    val transmissionUsername: String = "",
    val transmissionPassword: String = "",
    val realDebridApiKey: String = "",
    val torBoxApiKey: String = "",
    val privacyIncognitoMode: Boolean = false
) {
    val isMalOAuthConnected: Boolean get() = malAccessToken.isNotBlank()
    val isAniListConnected: Boolean get() = anilistAccessToken.isNotBlank()
    val isRealDebridConfigured: Boolean get() = realDebridApiKey.isNotBlank()
    val isTorBoxConfigured: Boolean get() = torBoxApiKey.isNotBlank()
}

/**
 * Thread-safe SharedPreferences-backed store shared across DI, UI screens, and WebView portal.
 */
class AppBrokerPreferences private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val vault = SecureCredentialVault.getInstance(context.applicationContext)
    private val _state = MutableStateFlow(loadSnapshot())
    val state: StateFlow<BrokerSettingsSnapshot> = _state.asStateFlow()

    val current: BrokerSettingsSnapshot
        get() = _state.value

    val isVaultKeystoreBacked: Boolean
        get() = vault.isKeystoreBacked()

    private fun readAndMigrateSecret(vaultKey: String, legacyPlainPrefKey: String): String {
        val legacy = prefs.getString(legacyPlainPrefKey, "").orEmpty()
        val resolved = vault.migrateFromPlaintextIfPresent(vaultKey, legacy)
        if (legacy.isNotBlank() && resolved.isNotBlank()) {
            // Wipe legacy plaintext secret once encrypted into Android Keystore
            prefs.edit().remove(legacyPlainPrefKey).apply()
        }
        return resolved.ifBlank { legacy }
    }

    private fun loadSnapshot(): BrokerSettingsSnapshot {
        val themeStr = prefs.getString(KEY_THEME_MODE, ThemeMode.Dark.name) ?: ThemeMode.Dark.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.Dark)
        val accentStr = prefs.getString(KEY_THEME_ACCENT, ThemeAccent.MidnightIndigo.name) ?: ThemeAccent.MidnightIndigo.name
        val accent = runCatching { ThemeAccent.valueOf(accentStr) }.getOrDefault(ThemeAccent.MidnightIndigo)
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
            aria2RpcSecret = readAndMigrateSecret(KEY_ARIA2_SECRET, KEY_ARIA2_SECRET),
            qbittorrentUrl = prefs.getString(KEY_QBIT_URL, "") ?: "",
            qbittorrentUsername = prefs.getString(KEY_QBIT_USER, "") ?: "",
            qbittorrentPassword = readAndMigrateSecret(KEY_QBIT_PASS, KEY_QBIT_PASS),
            batchChunkSize = prefs.getInt(KEY_BATCH_CHUNK_SIZE, 25).let { if (it <= 0) 0 else it.coerceIn(5, 100) },
            compactMagnetsForBatch = prefs.getBoolean(KEY_COMPACT_MAGNETS_BATCH, true),
            autoNextDelayMs = prefs.getLong(KEY_AUTO_NEXT_DELAY_MS, 650L).coerceIn(300L, 2500L),
            malClientId = prefs.getString(KEY_MAL_CLIENT_ID, "") ?: "",
            malUsername = prefs.getString(KEY_MAL_USERNAME, "") ?: "",
            malAccessToken = readAndMigrateSecret(KEY_MAL_ACCESS_TOKEN, KEY_MAL_ACCESS_TOKEN),
            malRefreshToken = readAndMigrateSecret(KEY_MAL_REFRESH_TOKEN, KEY_MAL_REFRESH_TOKEN),
            malTokenExpiresAtMs = prefs.getLong(KEY_MAL_TOKEN_EXPIRES, 0L),
            malAutoSync = prefs.getBoolean(KEY_MAL_AUTO_SYNC, true),
            malConflictPolicy = prefs.getString(KEY_MAL_CONFLICT_POLICY, "latest_wins") ?: "latest_wins",
            malLastSyncedAtMs = prefs.getLong(KEY_MAL_LAST_SYNCED, 0L),
            malPendingVerifier = prefs.getString(KEY_MAL_PENDING_VERIFIER, "") ?: "",
            malPendingState = prefs.getString(KEY_MAL_PENDING_STATE, "") ?: "",
            torrServeUrl = prefs.getString(KEY_TORRSERVE_URL, "") ?: "",
            remoteMediaBaseUrl = prefs.getString(KEY_REMOTE_MEDIA_BASE_URL, "") ?: "",
            qbitSequentialByDefault = prefs.getBoolean(KEY_QBIT_SEQUENTIAL_DEFAULT, true),
            autoMarkWatchedOnComplete = prefs.getBoolean(KEY_AUTO_MARK_WATCHED, true),
            confirmBeforeMalSync = prefs.getBoolean(KEY_CONFIRM_BEFORE_MAL_SYNC, true),
            minReleaseMatchConfidence = prefs.getString(KEY_MIN_MATCH_CONFIDENCE, "HIGH_CONFIDENCE") ?: "HIGH_CONFIDENCE",
            nyaaProviderEnabled = prefs.getBoolean(KEY_NYAA_PROVIDER_ENABLED, true),
            nyaaHideRemakes = prefs.getBoolean(KEY_NYAA_HIDE_REMAKES, false),
            nyaaTrustedOnly = prefs.getBoolean(KEY_NYAA_TRUSTED_ONLY, false),
            preferredAudioLanguage = prefs.getString(KEY_PREFERRED_AUDIO_LANG, "ja") ?: "ja",
            preferredSubtitleLanguage = prefs.getString(KEY_PREFERRED_SUB_LANG, "ar") ?: "ar",
            subtitleFontSizeSp = prefs.getFloat(KEY_SUB_FONT_SIZE_SP, 18f).coerceIn(12f, 32f),
            subtitleShowBackground = prefs.getBoolean(KEY_SUB_SHOW_BG, true),
            subtitleColorHex = prefs.getLong(KEY_SUB_COLOR_HEX, 0xFFFFFFFFL),
            autoNextEpisode = prefs.getBoolean(KEY_AUTO_NEXT_EPISODE, true),
            homeDefaultTab = prefs.getInt(KEY_HOME_DEFAULT_TAB, 0).coerceIn(0, 1),
            searchDefaultTab = prefs.getInt(KEY_SEARCH_DEFAULT_TAB, 0).coerceIn(0, 1),
            autoSkipIntroOutro = prefs.getBoolean(KEY_AUTO_SKIP_INTRO_OUTRO, false),
            clipboardLinkDetectorEnabled = prefs.getBoolean(KEY_CLIPBOARD_LINK_DETECTOR, true),
            hideFillerEpisodesDefault = prefs.getBoolean(KEY_HIDE_FILLER_EPISODES_DEFAULT, false),
            anilistClientId = prefs.getString(KEY_ANILIST_CLIENT_ID, "") ?: "",
            anilistUsername = prefs.getString(KEY_ANILIST_USERNAME, "") ?: "",
            anilistAccessToken = readAndMigrateSecret(KEY_ANILIST_ACCESS_TOKEN, KEY_ANILIST_ACCESS_TOKEN),
            anilistAutoSync = prefs.getBoolean(KEY_ANILIST_AUTO_SYNC, true),
            transmissionUrl = prefs.getString(KEY_TRANSMISSION_URL, "") ?: "",
            transmissionUsername = prefs.getString(KEY_TRANSMISSION_USER, "") ?: "",
            transmissionPassword = readAndMigrateSecret(KEY_TRANSMISSION_PASS, KEY_TRANSMISSION_PASS),
            realDebridApiKey = readAndMigrateSecret(KEY_REAL_DEBRID_API_KEY, KEY_REAL_DEBRID_API_KEY),
            torBoxApiKey = readAndMigrateSecret(KEY_TORBOX_API_KEY, KEY_TORBOX_API_KEY),
            privacyIncognitoMode = prefs.getBoolean(KEY_PRIVACY_INCOGNITO, false)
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
            .remove(KEY_ARIA2_SECRET)
            .apply()
        vault.putSecret(KEY_ARIA2_SECRET, cleanSecret)
        _state.value = _state.value.copy(aria2RpcUrl = cleanUrl, aria2RpcSecret = cleanSecret)
    }

    fun setQbittorrentConfig(baseUrl: String, username: String, password: String) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        prefs.edit()
            .putString(KEY_QBIT_URL, cleanUrl)
            .putString(KEY_QBIT_USER, username.trim())
            .remove(KEY_QBIT_PASS)
            .apply()
        vault.putSecret(KEY_QBIT_PASS, password)
        _state.value = _state.value.copy(
            qbittorrentUrl = cleanUrl,
            qbittorrentUsername = username.trim(),
            qbittorrentPassword = password
        )
    }

    fun setMalClientConfig(clientId: String, username: String, autoSync: Boolean, conflictPolicy: String) {
        val cid = clientId.trim()
        val user = username.trim()
        val policy = conflictPolicy.trim().ifBlank { "latest_wins" }
        prefs.edit()
            .putString(KEY_MAL_CLIENT_ID, cid)
            .putString(KEY_MAL_USERNAME, user)
            .putBoolean(KEY_MAL_AUTO_SYNC, autoSync)
            .putString(KEY_MAL_CONFLICT_POLICY, policy)
            .apply()
        _state.value = _state.value.copy(
            malClientId = cid,
            malUsername = user,
            malAutoSync = autoSync,
            malConflictPolicy = policy
        )
    }

    fun setMalUsername(username: String) {
        val clean = username.trim()
        prefs.edit().putString(KEY_MAL_USERNAME, clean).apply()
        _state.value = _state.value.copy(malUsername = clean)
    }

    fun setMalAutoSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MAL_AUTO_SYNC, enabled).apply()
        _state.value = _state.value.copy(malAutoSync = enabled)
    }

    fun setMalConflictPolicy(policy: String) {
        val clean = policy.trim().ifBlank { "latest_wins" }
        prefs.edit().putString(KEY_MAL_CONFLICT_POLICY, clean).apply()
        _state.value = _state.value.copy(malConflictPolicy = clean)
    }

    fun setMalPendingPkce(verifier: String, state: String) {
        prefs.edit()
            .putString(KEY_MAL_PENDING_VERIFIER, verifier)
            .putString(KEY_MAL_PENDING_STATE, state)
            .apply()
        _state.value = _state.value.copy(malPendingVerifier = verifier, malPendingState = state)
    }

    fun setMalAuthToken(accessToken: String, refreshToken: String, expiresAtMs: Long, username: String? = null) {
        vault.putSecret(KEY_MAL_ACCESS_TOKEN, accessToken)
        vault.putSecret(KEY_MAL_REFRESH_TOKEN, refreshToken)
        val editor = prefs.edit()
            .remove(KEY_MAL_ACCESS_TOKEN)
            .remove(KEY_MAL_REFRESH_TOKEN)
            .putLong(KEY_MAL_TOKEN_EXPIRES, expiresAtMs)
            .putString(KEY_MAL_PENDING_VERIFIER, "")
            .putString(KEY_MAL_PENDING_STATE, "")
        if (!username.isNullOrBlank()) {
            editor.putString(KEY_MAL_USERNAME, username.trim())
        }
        editor.apply()
        _state.value = _state.value.copy(
            malAccessToken = accessToken,
            malRefreshToken = refreshToken,
            malTokenExpiresAtMs = expiresAtMs,
            malPendingVerifier = "",
            malPendingState = "",
            malUsername = username?.trim()?.takeIf { it.isNotBlank() } ?: _state.value.malUsername
        )
    }

    fun setMalLastSyncedAtMs(ts: Long) {
        prefs.edit().putLong(KEY_MAL_LAST_SYNCED, ts).apply()
        _state.value = _state.value.copy(malLastSyncedAtMs = ts)
    }

    fun disconnectMalOAuth() {
        vault.putSecret(KEY_MAL_ACCESS_TOKEN, "")
        vault.putSecret(KEY_MAL_REFRESH_TOKEN, "")
        prefs.edit()
            .remove(KEY_MAL_ACCESS_TOKEN)
            .remove(KEY_MAL_REFRESH_TOKEN)
            .putLong(KEY_MAL_TOKEN_EXPIRES, 0L)
            .putString(KEY_MAL_PENDING_VERIFIER, "")
            .putString(KEY_MAL_PENDING_STATE, "")
            .apply()
        _state.value = _state.value.copy(
            malAccessToken = "",
            malRefreshToken = "",
            malTokenExpiresAtMs = 0L,
            malPendingVerifier = "",
            malPendingState = ""
        )
    }

    fun setTorrServeUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        prefs.edit().putString(KEY_TORRSERVE_URL, clean).apply()
        _state.value = _state.value.copy(torrServeUrl = clean)
    }

    fun setRemoteMediaBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        prefs.edit().putString(KEY_REMOTE_MEDIA_BASE_URL, clean).apply()
        _state.value = _state.value.copy(remoteMediaBaseUrl = clean)
    }

    fun setQbitSequentialByDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_QBIT_SEQUENTIAL_DEFAULT, enabled).apply()
        _state.value = _state.value.copy(qbitSequentialByDefault = enabled)
    }

    fun setAutoMarkWatchedOnComplete(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_MARK_WATCHED, enabled).apply()
        _state.value = _state.value.copy(autoMarkWatchedOnComplete = enabled)
    }

    fun setConfirmBeforeMalSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_BEFORE_MAL_SYNC, enabled).apply()
        _state.value = _state.value.copy(confirmBeforeMalSync = enabled)
    }

    fun setMinReleaseMatchConfidence(level: String) {
        prefs.edit().putString(KEY_MIN_MATCH_CONFIDENCE, level).apply()
        _state.value = _state.value.copy(minReleaseMatchConfidence = level)
    }

    fun setNyaaProviderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NYAA_PROVIDER_ENABLED, enabled).apply()
        _state.value = _state.value.copy(nyaaProviderEnabled = enabled)
    }

    fun setNyaaHideRemakes(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NYAA_HIDE_REMAKES, enabled).apply()
        _state.value = _state.value.copy(nyaaHideRemakes = enabled)
    }

    fun setNyaaTrustedOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NYAA_TRUSTED_ONLY, enabled).apply()
        _state.value = _state.value.copy(nyaaTrustedOnly = enabled)
    }

    fun setPreferredAudioLanguage(lang: String) {
        prefs.edit().putString(KEY_PREFERRED_AUDIO_LANG, lang).apply()
        _state.value = _state.value.copy(preferredAudioLanguage = lang)
    }

    fun setPreferredSubtitleLanguage(lang: String) {
        prefs.edit().putString(KEY_PREFERRED_SUB_LANG, lang).apply()
        _state.value = _state.value.copy(preferredSubtitleLanguage = lang)
    }

    fun setSubtitleStyle(fontSizeSp: Float, showBackground: Boolean, colorHex: Long) {
        val clamped = fontSizeSp.coerceIn(12f, 32f)
        prefs.edit()
            .putFloat(KEY_SUB_FONT_SIZE_SP, clamped)
            .putBoolean(KEY_SUB_SHOW_BG, showBackground)
            .putLong(KEY_SUB_COLOR_HEX, colorHex)
            .apply()
        _state.value = _state.value.copy(
            subtitleFontSizeSp = clamped,
            subtitleShowBackground = showBackground,
            subtitleColorHex = colorHex
        )
    }

    fun setAutoNextEpisode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_NEXT_EPISODE, enabled).apply()
        _state.value = _state.value.copy(autoNextEpisode = enabled)
    }

    fun setHomeDefaultTab(tab: Int) {
        val clamped = tab.coerceIn(0, 1)
        prefs.edit().putInt(KEY_HOME_DEFAULT_TAB, clamped).apply()
        _state.value = _state.value.copy(homeDefaultTab = clamped)
    }

    fun setSearchDefaultTab(tab: Int) {
        val clamped = tab.coerceIn(0, 1)
        prefs.edit().putInt(KEY_SEARCH_DEFAULT_TAB, clamped).apply()
        _state.value = _state.value.copy(searchDefaultTab = clamped)
    }

    fun setAutoSkipIntroOutro(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SKIP_INTRO_OUTRO, enabled).apply()
        _state.value = _state.value.copy(autoSkipIntroOutro = enabled)
    }

    fun setClipboardLinkDetectorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_LINK_DETECTOR, enabled).apply()
        _state.value = _state.value.copy(clipboardLinkDetectorEnabled = enabled)
    }

    fun setHideFillerEpisodesDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_FILLER_EPISODES_DEFAULT, enabled).apply()
        _state.value = _state.value.copy(hideFillerEpisodesDefault = enabled)
    }

    fun setAniListConfig(clientId: String, autoSync: Boolean) {
        val cleanId = clientId.trim()
        prefs.edit()
            .putString(KEY_ANILIST_CLIENT_ID, cleanId)
            .putBoolean(KEY_ANILIST_AUTO_SYNC, autoSync)
            .apply()
        _state.value = _state.value.copy(anilistClientId = cleanId, anilistAutoSync = autoSync)
    }

    fun setAniListToken(accessToken: String, username: String = _state.value.anilistUsername) {
        val cleanTok = accessToken.trim()
        val cleanUser = username.trim()
        vault.putSecret(KEY_ANILIST_ACCESS_TOKEN, cleanTok)
        prefs.edit().remove(KEY_ANILIST_ACCESS_TOKEN).putString(KEY_ANILIST_USERNAME, cleanUser).apply()
        _state.value = _state.value.copy(anilistAccessToken = cleanTok, anilistUsername = cleanUser)
    }

    fun disconnectAniList() {
        vault.putSecret(KEY_ANILIST_ACCESS_TOKEN, "")
        prefs.edit().remove(KEY_ANILIST_ACCESS_TOKEN).putString(KEY_ANILIST_USERNAME, "").apply()
        _state.value = _state.value.copy(anilistAccessToken = "", anilistUsername = "")
    }

    fun setTransmissionConfig(url: String, username: String, password: String) {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanUser = username.trim()
        vault.putSecret(KEY_TRANSMISSION_PASS, password)
        prefs.edit()
            .putString(KEY_TRANSMISSION_URL, cleanUrl)
            .putString(KEY_TRANSMISSION_USER, cleanUser)
            .remove(KEY_TRANSMISSION_PASS)
            .apply()
        _state.value = _state.value.copy(
            transmissionUrl = cleanUrl,
            transmissionUsername = cleanUser,
            transmissionPassword = password
        )
    }

    fun setRealDebridApiKey(apiKey: String) {
        val clean = apiKey.trim()
        vault.putSecret(KEY_REAL_DEBRID_API_KEY, clean)
        prefs.edit().remove(KEY_REAL_DEBRID_API_KEY).apply()
        _state.value = _state.value.copy(realDebridApiKey = clean)
    }

    fun setTorBoxApiKey(apiKey: String) {
        val clean = apiKey.trim()
        vault.putSecret(KEY_TORBOX_API_KEY, clean)
        prefs.edit().remove(KEY_TORBOX_API_KEY).apply()
        _state.value = _state.value.copy(torBoxApiKey = clean)
    }

    fun setPrivacyIncognitoMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY_INCOGNITO, enabled).apply()
        _state.value = _state.value.copy(privacyIncognitoMode = enabled)
    }

    /**
     * Exports non-secret user preferences for unified backup (explicitly excludes all tokens/passwords).
     */
    fun exportNonSecretPreferencesJson(): org.json.JSONObject = org.json.JSONObject().apply {
        val s = _state.value
        put("themeMode", s.themeMode.name)
        put("themeAccent", s.themeAccent.name)
        put("feedDisplayMode", s.feedDisplayMode.name)
        put("nyaaMirrorUrl", s.nyaaMirrorUrl)
        put("preferredAudioLanguage", s.preferredAudioLanguage)
        put("preferredSubtitleLanguage", s.preferredSubtitleLanguage)
        put("subtitleFontSizeSp", s.subtitleFontSizeSp.toDouble())
        put("subtitleShowBackground", s.subtitleShowBackground)
        put("subtitleColorHex", s.subtitleColorHex)
        put("autoNextEpisode", s.autoNextEpisode)
        put("autoSkipIntroOutro", s.autoSkipIntroOutro)
        put("clipboardLinkDetectorEnabled", s.clipboardLinkDetectorEnabled)
        put("hideFillerEpisodesDefault", s.hideFillerEpisodesDefault)
        put("nyaaHideRemakes", s.nyaaHideRemakes)
        put("nyaaTrustedOnly", s.nyaaTrustedOnly)
        put("privacyIncognitoMode", s.privacyIncognitoMode)
        put("homeDefaultTab", s.homeDefaultTab)
        put("searchDefaultTab", s.searchDefaultTab)
    }

    fun importNonSecretPreferencesJson(obj: org.json.JSONObject) {
        obj.optString("themeMode").takeIf { it.isNotBlank() }?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()?.let(::setThemeMode)
        }
        obj.optString("themeAccent").takeIf { it.isNotBlank() }?.let {
            runCatching { ThemeAccent.valueOf(it) }.getOrNull()?.let(::setThemeAccent)
        }
        obj.optString("feedDisplayMode").takeIf { it.isNotBlank() }?.let {
            runCatching { FeedDisplayMode.valueOf(it) }.getOrNull()?.let(::setFeedDisplayMode)
        }
        obj.optString("nyaaMirrorUrl").takeIf { it.isNotBlank() }?.let(::setNyaaMirror)
        obj.optString("preferredAudioLanguage").takeIf { it.isNotBlank() }?.let(::setPreferredAudioLanguage)
        obj.optString("preferredSubtitleLanguage").takeIf { it.isNotBlank() }?.let(::setPreferredSubtitleLanguage)
        if (obj.has("subtitleFontSizeSp")) {
            setSubtitleStyle(
                obj.optDouble("subtitleFontSizeSp", _state.value.subtitleFontSizeSp.toDouble()).toFloat(),
                obj.optBoolean("subtitleShowBackground", _state.value.subtitleShowBackground),
                obj.optLong("subtitleColorHex", _state.value.subtitleColorHex)
            )
        }
        if (obj.has("autoNextEpisode")) setAutoNextEpisode(obj.optBoolean("autoNextEpisode"))
        if (obj.has("autoSkipIntroOutro")) setAutoSkipIntroOutro(obj.optBoolean("autoSkipIntroOutro"))
        if (obj.has("clipboardLinkDetectorEnabled")) setClipboardLinkDetectorEnabled(obj.optBoolean("clipboardLinkDetectorEnabled"))
        if (obj.has("hideFillerEpisodesDefault")) setHideFillerEpisodesDefault(obj.optBoolean("hideFillerEpisodesDefault"))
        if (obj.has("nyaaHideRemakes")) setNyaaHideRemakes(obj.optBoolean("nyaaHideRemakes"))
        if (obj.has("nyaaTrustedOnly")) setNyaaTrustedOnly(obj.optBoolean("nyaaTrustedOnly"))
        if (obj.has("privacyIncognitoMode")) setPrivacyIncognitoMode(obj.optBoolean("privacyIncognitoMode"))
        if (obj.has("homeDefaultTab")) setHomeDefaultTab(obj.optInt("homeDefaultTab"))
        if (obj.has("searchDefaultTab")) setSearchDefaultTab(obj.optInt("searchDefaultTab"))
    }

    fun wipeAllCredentials() {
        vault.clearAll()
        disconnectMalOAuth()
        disconnectAniList()
        setAria2Config("", "")
        setQbittorrentConfig("", "", "")
        setTransmissionConfig("", "", "")
        setRealDebridApiKey("")
        setTorBoxApiKey("")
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
        private const val KEY_MAL_CLIENT_ID = "mal_client_id"
        private const val KEY_MAL_USERNAME = "mal_username"
        private const val KEY_MAL_ACCESS_TOKEN = "mal_access_token"
        private const val KEY_MAL_REFRESH_TOKEN = "mal_refresh_token"
        private const val KEY_MAL_TOKEN_EXPIRES = "mal_token_expires_ms"
        private const val KEY_MAL_AUTO_SYNC = "mal_auto_sync"
        private const val KEY_MAL_CONFLICT_POLICY = "mal_conflict_policy"
        private const val KEY_MAL_LAST_SYNCED = "mal_last_synced_ms"
        private const val KEY_MAL_PENDING_VERIFIER = "mal_pending_verifier"
        private const val KEY_MAL_PENDING_STATE = "mal_pending_state"
        private const val KEY_TORRSERVE_URL = "torrserve_url"
        private const val KEY_REMOTE_MEDIA_BASE_URL = "remote_media_base_url"
        private const val KEY_QBIT_SEQUENTIAL_DEFAULT = "qbit_sequential_default"
        private const val KEY_AUTO_MARK_WATCHED = "auto_mark_watched_complete"
        private const val KEY_CONFIRM_BEFORE_MAL_SYNC = "confirm_before_mal_sync"
        private const val KEY_MIN_MATCH_CONFIDENCE = "min_release_match_confidence"
        private const val KEY_NYAA_PROVIDER_ENABLED = "nyaa_provider_enabled"
        private const val KEY_NYAA_HIDE_REMAKES = "nyaa_hide_remakes"
        private const val KEY_NYAA_TRUSTED_ONLY = "nyaa_trusted_only"
        private const val KEY_PREFERRED_AUDIO_LANG = "preferred_audio_lang"
        private const val KEY_PREFERRED_SUB_LANG = "preferred_sub_lang"
        private const val KEY_SUB_FONT_SIZE_SP = "subtitle_font_size_sp"
        private const val KEY_SUB_SHOW_BG = "subtitle_show_bg"
        private const val KEY_SUB_COLOR_HEX = "subtitle_color_hex"
        private const val KEY_AUTO_NEXT_EPISODE = "auto_next_episode"
        private const val KEY_HOME_DEFAULT_TAB = "home_default_tab"
        private const val KEY_SEARCH_DEFAULT_TAB = "search_default_tab"
        private const val KEY_AUTO_SKIP_INTRO_OUTRO = "auto_skip_intro_outro"
        private const val KEY_CLIPBOARD_LINK_DETECTOR = "clipboard_link_detector"
        private const val KEY_HIDE_FILLER_EPISODES_DEFAULT = "hide_filler_episodes_default"
        private const val KEY_ANILIST_CLIENT_ID = "anilist_client_id"
        private const val KEY_ANILIST_USERNAME = "anilist_username"
        private const val KEY_ANILIST_ACCESS_TOKEN = "anilist_access_token"
        private const val KEY_ANILIST_AUTO_SYNC = "anilist_auto_sync"
        private const val KEY_TRANSMISSION_URL = "transmission_url"
        private const val KEY_TRANSMISSION_USER = "transmission_user"
        private const val KEY_TRANSMISSION_PASS = "transmission_pass"
        private const val KEY_REAL_DEBRID_API_KEY = "real_debrid_api_key"
        private const val KEY_TORBOX_API_KEY = "torbox_api_key"
        private const val KEY_PRIVACY_INCOGNITO = "privacy_incognito_mode"

        @Volatile
        private var instance: AppBrokerPreferences? = null

        fun getInstance(context: Context): AppBrokerPreferences {
            return instance ?: synchronized(this) {
                instance ?: AppBrokerPreferences(context).also { instance = it }
            }
        }
    }
}
