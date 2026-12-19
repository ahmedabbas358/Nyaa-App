package com.aniflow.core.ui.util

import android.util.Base64
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.network.HttpClientFactory
import com.aniflow.core.ui.settings.BrokerSettingsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Result of pushing a batch of releases to a self-hosted Aria2 or qBittorrent server.
 */
data class RemoteServerRelayResult(
    val serverName: String,
    val totalRequested: Int,
    val acceptedCount: Int,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = errorMessage == null && acceptedCount > 0
}

/**
 * Direct HTTP/JSON-RPC Multi-Download Relay for self-hosted NAS/PC torrent servers:
 * - Aria2 JSON-RPC (`system.multicall` -> `aria2.addUri` / `aria2.addTorrent`)
 * - qBittorrent WebUI API v2 (`/api/v2/auth/login` + `/api/v2/torrents/add`)
 */
object RemoteServerRelay {

    private val client by lazy {
        HttpClientFactory.createOkHttpClient(connectTimeoutSec = 10, readTimeoutSec = 25)
    }

    suspend fun pushToAria2(
        rpcUrl: String,
        secret: String,
        items: List<Pair<String, String>>,
        torrentPayloads: Map<String, ByteArray> = emptyMap()
    ): RemoteServerRelayResult = withContext(Dispatchers.IO) {
        val cleanRpcUrl = rpcUrl.trim()
        if (cleanRpcUrl.isBlank()) {
            return@withContext RemoteServerRelayResult("Aria2", items.size, 0, "Aria2 RPC URL is not configured")
        }
        if (items.isEmpty()) {
            return@withContext RemoteServerRelayResult("Aria2", 0, 0, "No items to relay")
        }

        try {
            val calls = JSONArray()
            val tokenPrefix = secret.trim().takeIf { it.isNotBlank() }?.let { "token:$it" }

            for ((title, uri) in items) {
                val payload = torrentPayloads[uri]
                val methodName: String
                val params = JSONArray()
                if (tokenPrefix != null) params.put(tokenPrefix)

                if (payload != null) {
                    methodName = "aria2.addTorrent"
                    params.put(Base64.encodeToString(payload, Base64.NO_WRAP))
                } else {
                    methodName = "aria2.addUri"
                    val urisArray = JSONArray().apply {
                        put(if (uri.startsWith("magnet:?", ignoreCase = true)) MagnetBuilder.enrichMagnet(uri, title) else uri)
                    }
                    params.put(urisArray)
                }

                val callObj = JSONObject().apply {
                    put("methodName", methodName)
                    put("params", params)
                }
                calls.put(callObj)
            }

            val root = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", "nyaaflow-${System.currentTimeMillis()}")
                put("method", "system.multicall")
                put("params", JSONArray().apply { put(calls) })
            }

            val body = root.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(cleanRpcUrl).post(body).build()

            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext RemoteServerRelayResult(
                        "Aria2",
                        items.size,
                        0,
                        "HTTP ${res.code}: ${raw.take(120)}"
                    )
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (json?.has("error") == true) {
                    val err = json.optJSONObject("error")?.optString("message") ?: "Aria2 RPC error"
                    return@withContext RemoteServerRelayResult("Aria2", items.size, 0, err)
                }
                val resultArr = json?.optJSONArray("result")
                if (resultArr != null) {
                    var accepted = 0
                    var firstFault: String? = null
                    for (i in 0 until resultArr.length()) {
                        val entry = resultArr.opt(i)
                        if (entry is JSONArray) {
                            accepted++
                        } else if (entry is JSONObject && firstFault == null) {
                            firstFault = entry.optString("message").takeIf { it.isNotBlank() }
                                ?: "Aria2 RPC item fault"
                        }
                    }
                    if (accepted == 0) {
                        return@withContext RemoteServerRelayResult(
                            "Aria2",
                            items.size,
                            0,
                            firstFault ?: "Aria2 rejected batch request"
                        )
                    }
                    return@withContext RemoteServerRelayResult("Aria2", items.size, accepted)
                }
                RemoteServerRelayResult("Aria2", items.size, items.size)
            }
        } catch (e: Exception) {
            RemoteServerRelayResult("Aria2", items.size, 0, e.message ?: "Failed connecting to Aria2 RPC")
        }
    }

    suspend fun pushToQbittorrent(
        settings: BrokerSettingsSnapshot,
        items: List<Pair<String, String>>,
        torrentPayloads: Map<String, ByteArray> = emptyMap()
    ): RemoteServerRelayResult = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, "qBittorrent URL is not configured")
        }
        if (items.isEmpty()) {
            return@withContext RemoteServerRelayResult("qBittorrent", 0, 0, "No items to relay")
        }

        try {
            var sessionCookie = ""
            if (settings.qbittorrentUsername.isNotBlank() || settings.qbittorrentPassword.isNotBlank()) {
                val loginForm = FormBody.Builder()
                    .add("username", settings.qbittorrentUsername)
                    .add("password", settings.qbittorrentPassword)
                    .build()
                val loginReq = Request.Builder()
                    .url("$baseUrl/api/v2/auth/login")
                    .header("Origin", baseUrl)
                    .header("Referer", baseUrl)
                    .post(loginForm)
                    .build()
                client.newCall(loginReq).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful || body.equals("Fails.", ignoreCase = true)) {
                        return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, "qBittorrent login failed (HTTP ${res.code})")
                    }
                    sessionCookie = res.headers("Set-Cookie")
                        .map { it.substringBefore(';').trim() }
                        .filter { it.isNotBlank() }
                        .joinToString("; ")
                }
            }

            val urlItems = mutableListOf<Pair<String, String>>()
            val filePayloads = mutableListOf<Pair<String, ByteArray>>()
            for ((title, uri) in items) {
                val payload = torrentPayloads[uri]
                if (payload != null) {
                    filePayloads.add(title to payload)
                } else {
                    urlItems.add(title to uri)
                }
            }

            val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            if (urlItems.isNotEmpty()) {
                val urlsPayload = urlItems.joinToString("\n") { (title, uri) ->
                    if (uri.startsWith("magnet:?", ignoreCase = true)) MagnetBuilder.enrichMagnet(uri, title) else uri
                }
                multipartBuilder.addFormDataPart("urls", urlsPayload)
            }
            filePayloads.forEachIndexed { idx, (title, bytes) ->
                val safeName = title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(80).ifBlank { "release_$idx" }
                multipartBuilder.addFormDataPart(
                    "torrents",
                    "$safeName.torrent",
                    bytes.toRequestBody("application/x-bittorrent".toMediaType())
                )
            }
            val multipart = multipartBuilder.build()

            val addReqBuilder = Request.Builder()
                .url("$baseUrl/api/v2/torrents/add")
                .header("Origin", baseUrl)
                .header("Referer", baseUrl)
                .post(multipart)
            if (sessionCookie.isNotBlank()) {
                addReqBuilder.header("Cookie", sessionCookie)
            }
            val addReq = addReqBuilder.build()

            client.newCall(addReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful || raw.equals("Fails.", ignoreCase = true)) {
                    return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, "Failed to add torrents (HTTP ${res.code})")
                }
                RemoteServerRelayResult("qBittorrent", items.size, items.size)
            }
        } catch (e: Exception) {
            RemoteServerRelayResult("qBittorrent", items.size, 0, e.message ?: "Failed connecting to qBittorrent")
        }
    }

    suspend fun testAria2Connection(rpcUrl: String, secret: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanRpcUrl = rpcUrl.trim()
        if (cleanRpcUrl.isBlank()) return@withContext false to "Aria2 RPC URL is empty"
        try {
            val params = JSONArray().apply {
                secret.trim().takeIf { it.isNotBlank() }?.let { put("token:$it") }
            }
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", "nyaaflow-ping")
                put("method", "aria2.getVersion")
                put("params", params)
            }
            val req = Request.Builder()
                .url(cleanRpcUrl)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext false to "Aria2 HTTP ${res.code}"
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (json?.has("error") == true) {
                    val err = json.optJSONObject("error")?.optString("message") ?: "RPC error"
                    return@withContext false to "Aria2 error: $err"
                }
                val version = json?.optJSONObject("result")?.optString("version")?.ifBlank { null }
                true to (if (version != null) "Connected: Aria2 v$version" else "Connected to Aria2 RPC")
            }
        } catch (e: Exception) {
            false to (e.message ?: "Unable to reach Aria2 RPC")
        }
    }

    suspend fun testQbittorrentConnection(settings: BrokerSettingsSnapshot): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) return@withContext false to "qBittorrent URL is empty"
        try {
            var sessionCookie = ""
            if (settings.qbittorrentUsername.isNotBlank() || settings.qbittorrentPassword.isNotBlank()) {
                val loginForm = FormBody.Builder()
                    .add("username", settings.qbittorrentUsername)
                    .add("password", settings.qbittorrentPassword)
                    .build()
                val loginReq = Request.Builder()
                    .url("$baseUrl/api/v2/auth/login")
                    .header("Origin", baseUrl)
                    .header("Referer", baseUrl)
                    .post(loginForm)
                    .build()
                client.newCall(loginReq).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful || body.equals("Fails.", ignoreCase = true)) {
                        return@withContext false to "qBittorrent login failed (HTTP ${res.code})"
                    }
                    sessionCookie = res.headers("Set-Cookie")
                        .map { it.substringBefore(';').trim() }
                        .filter { it.isNotBlank() }
                        .joinToString("; ")
                }
            }
            val verReqBuilder = Request.Builder()
                .url("$baseUrl/api/v2/app/version")
                .header("Origin", baseUrl)
                .header("Referer", baseUrl)
            if (sessionCookie.isNotBlank()) verReqBuilder.header("Cookie", sessionCookie)
            client.newCall(verReqBuilder.build()).execute().use { res ->
                val ver = res.body?.string()?.trim().orEmpty()
                if (!res.isSuccessful) {
                    false to "qBittorrent HTTP ${res.code}"
                } else {
                    true to "Connected: qBittorrent ${ver.ifBlank { "WebUI" }}"
                }
            }
        } catch (e: Exception) {
            false to (e.message ?: "Unable to reach qBittorrent WebUI")
        }
    }
}
