package com.aniflow.core.ui.util

import android.util.Base64
import com.aniflow.core.common.anime.TransmissionJsonParser
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.common.torrent.RemoteFilePriority
import com.aniflow.core.common.torrent.RemoteTorrentFile
import com.aniflow.core.common.torrent.RemoteTorrentItem
import com.aniflow.core.common.torrent.RemoteTorrentJsonParser
import com.aniflow.core.common.torrent.TorrServeFileItem
import com.aniflow.core.common.torrent.TorrServeUrlBuilder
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
import java.util.concurrent.ConcurrentHashMap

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
 * Direct HTTP/JSON-RPC Multi-Download Relay & Live Torrent Control Center:
 * - Aria2 JSON-RPC (`system.multicall` -> `aria2.addUri` / `aria2.addTorrent`, `tellActive`/`Waiting`/`Stopped`, `pause`, `unpause`, `remove`, `getFiles`)
 * - qBittorrent WebUI API v2 (`/api/v2/auth/login`, `/torrents/add` with category & sequential flags, `/torrents/info`, `/torrents/files`, `/torrents/filePrio`, `/torrents/pause|resume|recheck|delete|toggleSequentialDownload|toggleFirstLastPiecePrio`)
 * - TorrServer MatriX HTTP API (`/echo`, `/stream/stat`, stream URL generation for instant Media3 ExoPlayer playback)
 */
object RemoteServerRelay {

    private val client by lazy {
        HttpClientFactory.createOkHttpClient(connectTimeoutSec = 10, readTimeoutSec = 25)
    }

    private val qbitCookieCache = ConcurrentHashMap<String, String>()
    private val transmissionSessionCache = ConcurrentHashMap<String, String>()

    suspend fun pushToAria2(
        rpcUrl: String,
        secret: String,
        items: List<Pair<String, String>>,
        torrentPayloads: Map<String, ByteArray> = emptyMap(),
        downloadDir: String? = null,
        prioritizeHeadTail: Boolean = true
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
            val options = JSONObject().apply {
                downloadDir?.trim()?.takeIf { it.isNotBlank() }?.let { put("dir", it) }
                if (prioritizeHeadTail) put("bt-prioritize-piece", "head,tail")
            }

            for ((title, uri) in items) {
                val payload = torrentPayloads[uri]
                val methodName: String
                val params = JSONArray()
                if (tokenPrefix != null) params.put(tokenPrefix)

                if (payload != null) {
                    methodName = "aria2.addTorrent"
                    params.put(Base64.encodeToString(payload, Base64.NO_WRAP))
                    params.put(JSONArray())
                    if (options.length() > 0) params.put(options)
                } else {
                    methodName = "aria2.addUri"
                    val urisArray = JSONArray().apply {
                        put(if (uri.startsWith("magnet:?", ignoreCase = true)) MagnetBuilder.enrichMagnet(uri, title) else uri)
                    }
                    params.put(urisArray)
                    if (options.length() > 0) params.put(options)
                }

                calls.put(
                    JSONObject().apply {
                        put("methodName", methodName)
                        put("params", params)
                    }
                )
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
                    return@withContext RemoteServerRelayResult("Aria2", items.size, 0, "HTTP ${res.code}: ${raw.take(120)}")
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
                        return@withContext RemoteServerRelayResult("Aria2", items.size, 0, firstFault ?: "Aria2 rejected batch request")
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
        torrentPayloads: Map<String, ByteArray> = emptyMap(),
        category: String? = null,
        savePath: String? = null,
        sequentialDownload: Boolean = settings.qbitSequentialByDefault,
        firstLastPiecePrio: Boolean = settings.qbitSequentialByDefault
    ): RemoteServerRelayResult = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, "qBittorrent URL is not configured")
        }
        if (items.isEmpty()) {
            return@withContext RemoteServerRelayResult("qBittorrent", 0, 0, "No items to relay")
        }

        try {
            val cookie = obtainQbitCookie(settings, forceRelogin = false)
                .getOrElse { return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, it.message) }

            val urlItems = mutableListOf<Pair<String, String>>()
            val filePayloads = mutableListOf<Pair<String, ByteArray>>()
            for ((title, uri) in items) {
                val payload = torrentPayloads[uri]
                if (payload != null) filePayloads.add(title to payload) else urlItems.add(title to uri)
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
            category?.trim()?.takeIf { it.isNotBlank() }?.let { multipartBuilder.addFormDataPart("category", it) }
            savePath?.trim()?.takeIf { it.isNotBlank() }?.let { multipartBuilder.addFormDataPart("savepath", it) }
            if (sequentialDownload) multipartBuilder.addFormDataPart("sequentialDownload", "true")
            if (firstLastPiecePrio) multipartBuilder.addFormDataPart("firstLastPiecePrio", "true")
            val multipart = multipartBuilder.build()

            val sendOnce: (String) -> Pair<Boolean, Int> = { ck ->
                val reqBuilder = Request.Builder()
                    .url("$baseUrl/api/v2/torrents/add")
                    .header("Origin", baseUrl)
                    .header("Referer", baseUrl)
                    .post(multipart)
                if (ck.isNotBlank()) reqBuilder.header("Cookie", ck)
                client.newCall(reqBuilder.build()).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    (res.isSuccessful && !raw.equals("Fails.", ignoreCase = true)) to res.code
                }
            }

            var (ok, code) = sendOnce(cookie)
            if (!ok && code == 403) {
                val refreshed = obtainQbitCookie(settings, forceRelogin = true).getOrNull().orEmpty()
                if (refreshed.isNotBlank()) {
                    val retry = sendOnce(refreshed)
                    ok = retry.first
                    code = retry.second
                }
            }
            if (!ok) {
                return@withContext RemoteServerRelayResult("qBittorrent", items.size, 0, "Failed to add torrents (HTTP $code)")
            }
            RemoteServerRelayResult("qBittorrent", items.size, items.size)
        } catch (e: Exception) {
            RemoteServerRelayResult("qBittorrent", items.size, 0, e.message ?: "Failed connecting to qBittorrent")
        }
    }

    // ---- qBittorrent Live Control APIs ----

    suspend fun fetchQbittorrentTorrents(settings: BrokerSettingsSnapshot): Result<List<RemoteTorrentItem>> =
        withContext(Dispatchers.IO) {
            val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
            if (baseUrl.isBlank()) return@withContext Result.success(emptyList())
            executeQbitGet(settings, "$baseUrl/api/v2/torrents/info?sort=added_on&reverse=true")
                .map { RemoteTorrentJsonParser.parseQbittorrentTorrents(it) }
        }

    suspend fun fetchQbittorrentFiles(settings: BrokerSettingsSnapshot, hash: String): Result<List<RemoteTorrentFile>> =
        withContext(Dispatchers.IO) {
            val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
            if (baseUrl.isBlank()) return@withContext Result.success(emptyList())
            executeQbitGet(settings, "$baseUrl/api/v2/torrents/files?hash=$hash")
                .map { RemoteTorrentJsonParser.parseQbittorrentFiles(it) }
        }

    suspend fun controlQbittorrentAction(
        settings: BrokerSettingsSnapshot,
        hashes: List<String>,
        endpoint: String // "pause", "stop", "resume", "start", "recheck", "toggleSequentialDownload", "toggleFirstLastPiecePrio"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank() || hashes.isEmpty()) return@withContext Result.success(Unit)
        val form = FormBody.Builder().add("hashes", hashes.joinToString("|")).build()
        executeQbitPost(settings, "$baseUrl/api/v2/torrents/$endpoint", form).map { }
    }

    suspend fun deleteQbittorrentTorrent(
        settings: BrokerSettingsSnapshot,
        hashes: List<String>,
        deleteFiles: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank() || hashes.isEmpty()) return@withContext Result.success(Unit)
        val form = FormBody.Builder()
            .add("hashes", hashes.joinToString("|"))
            .add("deleteFiles", deleteFiles.toString())
            .build()
        executeQbitPost(settings, "$baseUrl/api/v2/torrents/delete", form).map { }
    }

    suspend fun setQbittorrentFilePriority(
        settings: BrokerSettingsSnapshot,
        hash: String,
        fileIndices: List<Int>,
        priority: RemoteFilePriority
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (baseUrl.isBlank() || fileIndices.isEmpty()) return@withContext Result.success(Unit)
        val form = FormBody.Builder()
            .add("hash", hash)
            .add("id", fileIndices.joinToString("|"))
            .add("priority", priority.qbitCode.toString())
            .build()
        executeQbitPost(settings, "$baseUrl/api/v2/torrents/filePrio", form).map { }
    }

    // ---- Aria2 Live Control APIs ----

    suspend fun fetchAria2Torrents(rpcUrl: String, secret: String): Result<List<RemoteTorrentItem>> =
        withContext(Dispatchers.IO) {
            val cleanUrl = rpcUrl.trim()
            if (cleanUrl.isBlank()) return@withContext Result.success(emptyList())
            val token = secret.trim().takeIf { it.isNotBlank() }?.let { "token:$it" }
            val keys = JSONArray(
                listOf("gid", "status", "totalLength", "completedLength", "uploadLength", "downloadSpeed", "uploadSpeed", "numSeeders", "connections", "dir", "bittorrent", "files")
            )
            fun call(method: String, vararg extra: Any): JSONObject = JSONObject().apply {
                put("methodName", method)
                put(
                    "params",
                    JSONArray().apply {
                        if (token != null) put(token)
                        extra.forEach { put(it) }
                    }
                )
            }
            val calls = JSONArray().apply {
                put(call("aria2.tellActive", keys))
                put(call("aria2.tellWaiting", 0, 100, keys))
                put(call("aria2.tellStopped", 0, 50, keys))
            }
            val root = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", "nyaaflow-list")
                put("method", "system.multicall")
                put("params", JSONArray().put(calls))
            }
            try {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .post(root.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Aria2 HTTP ${res.code}"))
                    val arr = JSONObject(raw).optJSONArray("result") ?: return@withContext Result.success(emptyList())
                    val merged = mutableListOf<RemoteTorrentItem>()
                    for (i in 0 until arr.length()) {
                        val bucket = arr.optJSONArray(i)?.optJSONArray(0) ?: continue
                        merged += RemoteTorrentJsonParser.parseAria2StatusArray(bucket.toString())
                    }
                    Result.success(merged)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchAria2Files(rpcUrl: String, secret: String, gid: String): Result<List<RemoteTorrentFile>> =
        withContext(Dispatchers.IO) {
            val cleanUrl = rpcUrl.trim()
            if (cleanUrl.isBlank()) return@withContext Result.success(emptyList())
            val params = JSONArray().apply {
                secret.trim().takeIf { it.isNotBlank() }?.let { put("token:$it") }
                put(gid)
            }
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", "nyaaflow-files")
                put("method", "aria2.getFiles")
                put("params", params)
            }
            try {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Aria2 HTTP ${res.code}"))
                    Result.success(RemoteTorrentJsonParser.parseAria2Files(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun controlAria2Action(
        rpcUrl: String,
        secret: String,
        method: String, // "aria2.pause", "aria2.unpause", "aria2.remove", "aria2.forceRemove"
        gid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUrl = rpcUrl.trim()
        if (cleanUrl.isBlank()) return@withContext Result.failure(IllegalStateException("Aria2 RPC URL is empty"))
        val params = JSONArray().apply {
            secret.trim().takeIf { it.isNotBlank() }?.let { put("token:$it") }
            put(gid)
        }
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", "nyaaflow-act")
            put("method", method)
            put("params", params)
        }
        try {
            val req = Request.Builder()
                .url(cleanUrl)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) Result.failure(IllegalStateException("Aria2 HTTP ${res.code}"))
                else Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---- TorrServe MatriX Streaming Server APIs ----

    suspend fun testTorrServeConnection(baseUrl: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val normalized = TorrServeUrlBuilder.normalizeBaseUrl(baseUrl)
        if (normalized.isBlank()) return@withContext false to "TorrServe URL is empty"
        try {
            val req = Request.Builder().url(TorrServeUrlBuilder.buildEchoUrl(normalized)).get().build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string()?.trim().orEmpty()
                if (res.isSuccessful) true to "Connected: TorrServe ${raw.take(40).ifBlank { "OK" }}"
                else false to "TorrServe HTTP ${res.code}"
            }
        } catch (e: Exception) {
            false to (e.message ?: "Unable to reach TorrServe")
        }
    }

    suspend fun fetchTorrServeFiles(baseUrl: String, magnetOrTorrentLink: String): Result<List<TorrServeFileItem>> =
        withContext(Dispatchers.IO) {
            val normalized = TorrServeUrlBuilder.normalizeBaseUrl(baseUrl)
            if (normalized.isBlank()) return@withContext Result.failure(IllegalStateException("TorrServe URL not configured"))
            try {
                val url = TorrServeUrlBuilder.buildStatUrl(normalized, magnetOrTorrentLink)
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("TorrServe HTTP ${res.code}"))
                    Result.success(RemoteTorrentJsonParser.parseTorrServeFiles(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // ---- Existing Ping Tests ----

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
                if (!res.isSuccessful) return@withContext false to "Aria2 HTTP ${res.code}"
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
        val res = executeQbitGet(settings, "$baseUrl/api/v2/app/version")
        res.fold(
            onSuccess = { ver -> true to "Connected: qBittorrent ${ver.trim().ifBlank { "WebUI" }}" },
            onFailure = { err -> false to (err.message ?: "Unable to reach qBittorrent WebUI") }
        )
    }

    // ---- Transmission RPC v17 APIs (with automatic 409 X-Transmission-Session-Id handshake) ----

    suspend fun testTransmissionConnection(settings: BrokerSettingsSnapshot): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val rpcUrl = resolveTransmissionRpcUrl(settings.transmissionUrl)
            if (rpcUrl.isBlank()) return@withContext false to "Transmission RPC URL is empty"
            val payload = JSONObject().apply { put("method", "session-get") }
            executeTransmissionRpc(settings, rpcUrl, payload).fold(
                onSuccess = { raw ->
                    val ver = runCatching { JSONObject(raw).optJSONObject("arguments")?.optString("version") }.getOrNull()
                    true to "Connected: Transmission ${ver?.ifBlank { "RPC" } ?: "RPC"}"
                },
                onFailure = { err -> false to (err.message ?: "Unable to reach Transmission RPC") }
            )
        }

    suspend fun pushToTransmission(
        settings: BrokerSettingsSnapshot,
        items: List<Pair<String, String>>
    ): RemoteServerRelayResult = withContext(Dispatchers.IO) {
        val rpcUrl = resolveTransmissionRpcUrl(settings.transmissionUrl)
        if (rpcUrl.isBlank()) {
            return@withContext RemoteServerRelayResult("Transmission", items.size, 0, "Transmission URL not configured")
        }
        var accepted = 0
        var lastError: String? = null
        for ((title, uri) in items) {
            val enriched = if (uri.startsWith("magnet:?", ignoreCase = true)) MagnetBuilder.enrichMagnet(uri, title) else uri
            val payload = JSONObject().apply {
                put("method", "torrent-add")
                put("arguments", JSONObject().apply { put("filename", enriched) })
            }
            val res = executeTransmissionRpc(settings, rpcUrl, payload)
            res.onSuccess { accepted++ }.onFailure { lastError = it.message }
        }
        if (accepted == 0) {
            RemoteServerRelayResult("Transmission", items.size, 0, lastError ?: "Transmission rejected items")
        } else {
            RemoteServerRelayResult("Transmission", items.size, accepted)
        }
    }

    suspend fun fetchTransmissionTorrents(settings: BrokerSettingsSnapshot): Result<List<RemoteTorrentItem>> =
        withContext(Dispatchers.IO) {
            val rpcUrl = resolveTransmissionRpcUrl(settings.transmissionUrl)
            if (rpcUrl.isBlank()) return@withContext Result.success(emptyList())
            val fields = JSONArray(
                listOf(
                    "hashString", "name", "totalSize", "leftUntilDone", "percentDone",
                    "rateDownload", "rateUpload", "status", "peersSendingToUs", "peersGettingFromUs",
                    "uploadedEver", "uploadRatio", "downloadDir"
                )
            )
            val payload = JSONObject().apply {
                put("method", "torrent-get")
                put("arguments", JSONObject().apply { put("fields", fields) })
            }
            executeTransmissionRpc(settings, rpcUrl, payload).map { TransmissionJsonParser.parseTorrents(it) }
        }

    suspend fun controlTransmissionAction(
        settings: BrokerSettingsSnapshot,
        hash: String,
        method: String // "torrent-start", "torrent-stop", "torrent-remove"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val rpcUrl = resolveTransmissionRpcUrl(settings.transmissionUrl)
        if (rpcUrl.isBlank()) return@withContext Result.failure(IllegalStateException("Transmission URL empty"))
        val payload = JSONObject().apply {
            put("method", method)
            put("arguments", JSONObject().apply { put("ids", JSONArray().put(hash)) })
        }
        executeTransmissionRpc(settings, rpcUrl, payload).map { }
    }

    private fun resolveTransmissionRpcUrl(raw: String): String {
        val clean = raw.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.endsWith("/transmission/rpc", ignoreCase = true)) clean else "$clean/transmission/rpc"
    }

    private fun executeTransmissionRpc(
        settings: BrokerSettingsSnapshot,
        rpcUrl: String,
        payload: JSONObject
    ): Result<String> = runCatching {
        val authHeader = if (settings.transmissionUsername.isNotBlank() || settings.transmissionPassword.isNotBlank()) {
            "Basic " + Base64.encodeToString(
                "${settings.transmissionUsername}:${settings.transmissionPassword}".toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
        } else null
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val sendOnce: (String?) -> Triple<Int, String, String?> = { sessionId ->
            val b = Request.Builder().url(rpcUrl).post(body)
            if (authHeader != null) b.header("Authorization", authHeader)
            if (!sessionId.isNullOrBlank()) b.header("X-Transmission-Session-Id", sessionId)
            client.newCall(b.build()).execute().use { res ->
                Triple(res.code, res.body?.string().orEmpty(), res.header("X-Transmission-Session-Id"))
            }
        }

        val cached = transmissionSessionCache[rpcUrl]
        var (code, raw, newSid) = sendOnce(cached)
        if (code == 409 && !newSid.isNullOrBlank()) {
            transmissionSessionCache[rpcUrl] = newSid
            val retry = sendOnce(newSid)
            code = retry.first
            raw = retry.second
        }
        if (code !in 200..299) error("Transmission HTTP $code")
        raw
    }

    // ---- Internal qBittorrent Auth Helpers ----

    private fun obtainQbitCookie(settings: BrokerSettingsSnapshot, forceRelogin: Boolean): Result<String> {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        if (settings.qbittorrentUsername.isBlank() && settings.qbittorrentPassword.isBlank()) {
            return Result.success("")
        }
        val cacheKey = "$baseUrl|${settings.qbittorrentUsername}"
        if (!forceRelogin) {
            qbitCookieCache[cacheKey]?.let { return Result.success(it) }
        }
        return try {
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
                    return Result.failure(IllegalStateException("qBittorrent login failed (HTTP ${res.code})"))
                }
                val cookie = res.headers("Set-Cookie")
                    .map { it.substringBefore(';').trim() }
                    .filter { it.isNotBlank() }
                    .joinToString("; ")
                if (cookie.isNotBlank()) qbitCookieCache[cacheKey] = cookie
                Result.success(cookie)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeQbitGet(settings: BrokerSettingsSnapshot, url: String): Result<String> {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        val cookie = obtainQbitCookie(settings, false).getOrElse { return Result.failure(it) }
        return try {
            val attempt: (String) -> Pair<Int, String> = { ck ->
                val b = Request.Builder().url(url).header("Origin", baseUrl).header("Referer", baseUrl)
                if (ck.isNotBlank()) b.header("Cookie", ck)
                client.newCall(b.build()).execute().use { res -> res.code to res.body?.string().orEmpty() }
            }
            var (code, body) = attempt(cookie)
            if (code == 403) {
                val fresh = obtainQbitCookie(settings, true).getOrNull().orEmpty()
                val retry = attempt(fresh)
                code = retry.first
                body = retry.second
            }
            if (code in 200..299) Result.success(body)
            else Result.failure(IllegalStateException("qBittorrent HTTP $code"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeQbitPost(settings: BrokerSettingsSnapshot, url: String, form: FormBody): Result<String> {
        val baseUrl = settings.qbittorrentUrl.trim().trimEnd('/')
        val cookie = obtainQbitCookie(settings, false).getOrElse { return Result.failure(it) }
        return try {
            val attempt: (String) -> Pair<Int, String> = { ck ->
                val b = Request.Builder().url(url).header("Origin", baseUrl).header("Referer", baseUrl).post(form)
                if (ck.isNotBlank()) b.header("Cookie", ck)
                client.newCall(b.build()).execute().use { res -> res.code to res.body?.string().orEmpty() }
            }
            var (code, body) = attempt(cookie)
            if (code == 403) {
                val fresh = obtainQbitCookie(settings, true).getOrNull().orEmpty()
                val retry = attempt(fresh)
                code = retry.first
                body = retry.second
            }
            if (code in 200..299) Result.success(body)
            else Result.failure(IllegalStateException("qBittorrent HTTP $code"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
