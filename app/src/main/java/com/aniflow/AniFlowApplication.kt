package com.aniflow

import android.app.Application
import android.webkit.CookieManager
import com.aniflow.core.network.NyaaSessionCookieStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.provider.nyaa.config.NyaaProviderConfig
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AniFlowApplication : Application() {

    @Inject
    lateinit var nyaaProviderConfig: NyaaProviderConfig

    override fun onCreate() {
        super.onCreate()
        val prefs = AppBrokerPreferences.getInstance(this)
        runCatching { nyaaProviderConfig.setMirror(prefs.current.nyaaMirrorUrl) }
        // Warm cached AniList/MAL posters into RAM (<5ms) so cards paint at 0ms synchronously
        runCatching { com.aniflow.core.ui.util.AnimeArtworkRepository.warmUpFromDisk(this) }
        // Schedule periodic AniList airing alerts for followed shows (respects POST_NOTIFICATIONS & user toggle)
        runCatching { com.aniflow.notifications.AiringEpisodeWorker.schedule(this) }

        // Bridge Android WebView CookieManager with OkHttp CookieJar for seamless Nyaa.si DDoS-Guard clearance
        runCatching {
            val webCookies = CookieManager.getInstance()
            webCookies.setAcceptCookie(true)
            NyaaSessionCookieStore.externalCookieLookup = { url ->
                runCatching { webCookies.getCookie(url) }.getOrNull()
            }
            NyaaSessionCookieStore.externalCookieWriter = { url, header ->
                runCatching { webCookies.setCookie(url, header) }
            }
        }
    }
}
