package com.aniflow.core.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe shared CookieJar that syncs DDoS-Guard clearance & user session cookies
 * between Android WebView CookieManager and OkHttp network requests.
 */
object NyaaSessionCookieStore : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    @Volatile
    var externalCookieLookup: ((url: String) -> String?)? = null

    @Volatile
    var externalCookieWriter: ((url: String, cookieHeader: String) -> Unit)? = null

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostKey = rootDomain(url.host)
        val bucket = cookieStore.getOrPut(hostKey) { mutableListOf() }
        synchronized(bucket) {
            for (cookie in cookies) {
                bucket.removeAll { it.name == cookie.name && it.path == cookie.path }
                if (cookie.expiresAt > System.currentTimeMillis()) {
                    bucket.add(cookie)
                }
            }
        }
        externalCookieWriter?.let { writer ->
            val targetUrl = url.toString()
            cookies.forEach { cookie ->
                writer(targetUrl, "${cookie.name}=${cookie.value}; path=${cookie.path}")
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val hostKey = rootDomain(url.host)
        val result = linkedMapOf<String, Cookie>()

        // Load cookies captured in WebView CookieManager (e.g. DDoS-Guard __ddg* tokens)
        externalCookieLookup?.invoke(url.toString())?.let { rawHeader ->
            rawHeader.split(';')
                .map { it.trim() }
                .filter { it.contains('=') }
                .forEach { pair ->
                    Cookie.parse(url, pair)?.let { parsed ->
                        result[parsed.name] = parsed
                    }
                }
        }

        val bucket = cookieStore[hostKey]
        if (bucket != null) {
            synchronized(bucket) {
                bucket.removeAll { it.expiresAt <= now }
                for (cookie in bucket) {
                    if (cookie.matches(url)) {
                        result[cookie.name] = cookie
                    }
                }
            }
        }

        return result.values.toList()
    }

    fun seedCookieHeader(urlString: String, rawCookieHeader: String) {
        val url = urlString.toHttpUrlOrNull() ?: return
        val parsed = rawCookieHeader.split(';')
            .map { it.trim() }
            .filter { it.contains('=') }
            .mapNotNull { Cookie.parse(url, it) }
        if (parsed.isNotEmpty()) {
            saveFromResponse(url, parsed)
        }
    }

    fun clearAll() {
        cookieStore.clear()
    }

    private fun rootDomain(host: String): String {
        val parts = host.lowercase().split('.')
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts[parts.size - 1]}" else host.lowercase()
    }
}
