package com.aniflow.core.common.torrent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class RemoteServerType(val label: String) {
    QBITTORRENT("qBittorrent"),
    ARIA2("Aria2"),
    TRANSMISSION("Transmission"),
    TORRSERVE("TorrServe")
}

enum class RemoteTorrentStatus(val labelEn: String, val labelAr: String) {
    DOWNLOADING("Downloading", "جاري التحميل"),
    SEEDING("Seeding", "بذر"),
    PAUSED("Paused", "متوقف"),
    QUEUED("Queued", "في الانتظار"),
    CHECKING("Checking", "فحص"),
    STALLED("Stalled", "متعثر"),
    METADATA("Metadata", "جلب البيانات"),
    COMPLETED("Completed", "مكتمل"),
    ERROR("Error", "خطأ")
}

enum class RemoteFilePriority(val qbitCode: Int, val labelEn: String, val labelAr: String) {
    SKIP(0, "Skip", "تخطي"),
    NORMAL(1, "Normal", "عادي"),
    HIGH(6, "High", "عالٍ"),
    MAXIMAL(7, "Max", "أقصى");

    companion object {
        fun fromQbitCode(code: Int): RemoteFilePriority = when {
            code <= 0 -> SKIP
            code >= 7 -> MAXIMAL
            code >= 6 -> HIGH
            else -> NORMAL
        }
    }
}

data class RemoteTorrentFile(
    val index: Int,
    val path: String,
    val sizeBytes: Long,
    val progress: Float,
    val priority: RemoteFilePriority = RemoteFilePriority.NORMAL
) {
    val fileName: String get() = path.substringAfterLast('/').substringAfterLast('\\')
    val isVideo: Boolean
        get() = fileName.substringAfterLast('.', "").lowercase() in setOf("mkv", "mp4", "webm", "avi", "mov", "m4v")
}

data class RemoteTorrentItem(
    val id: String, // infoHash for qBittorrent, gid for Aria2
    val name: String,
    val serverType: RemoteServerType,
    val sizeBytes: Long,
    val downloadedBytes: Long,
    val uploadedBytes: Long,
    val progress: Float,
    val downloadSpeedBps: Long,
    val uploadSpeedBps: Long,
    val etaSeconds: Long?,
    val seeders: Int,
    val leechers: Int,
    val ratio: Double,
    val status: RemoteTorrentStatus,
    val category: String = "",
    val savePath: String = "",
    val isSequential: Boolean = false,
    val addedAtEpochSec: Long = 0L
) {
    val canPlayStream: Boolean get() = progress >= 0.05f || status == RemoteTorrentStatus.COMPLETED
}

data class TorrServeFileItem(
    val id: Int, // 1-based TorrServer MatriX index
    val path: String,
    val sizeBytes: Long
) {
    val fileName: String get() = path.substringAfterLast('/').substringAfterLast('\\')
    val isVideo: Boolean
        get() = fileName.substringAfterLast('.', "").lowercase() in setOf("mkv", "mp4", "webm", "avi", "mov", "m4v")
}

/**
 * Pure-Kotlin JSON parsers for qBittorrent WebUI v2, Aria2 JSON-RPC, and TorrServer MatriX API.
 * Uses kotlinx.serialization so it is 100% JVM unit-testable with zero Android framework dependency.
 */
object RemoteTorrentJsonParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseQbittorrentTorrents(rawJson: String): List<RemoteTorrentItem> {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val hash = obj.str("hash")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val size = obj.long("total_size") ?: obj.long("size") ?: 0L
            val completed = obj.long("completed") ?: obj.long("downloaded") ?: 0L
            val rawState = obj.str("state").orEmpty()
            val status = mapQbittorrentState(rawState)
            val progress = obj.double("progress")?.toFloat()?.coerceIn(0f, 1f)
                ?: if (size > 0L) (completed.toFloat() / size.toFloat()).coerceIn(0f, 1f) else 0f
            val eta = obj.long("eta")?.takeIf { it in 0L..8_639_999L }

            RemoteTorrentItem(
                id = hash,
                name = obj.str("name").orEmpty().ifBlank { hash },
                serverType = RemoteServerType.QBITTORRENT,
                sizeBytes = size,
                downloadedBytes = completed,
                uploadedBytes = obj.long("uploaded") ?: 0L,
                progress = progress,
                downloadSpeedBps = obj.long("dlspeed") ?: 0L,
                uploadSpeedBps = obj.long("upspeed") ?: 0L,
                etaSeconds = eta,
                seeders = obj.int("num_seeds") ?: 0,
                leechers = obj.int("num_leechs") ?: 0,
                ratio = obj.double("ratio") ?: 0.0,
                status = status,
                category = obj.str("category").orEmpty(),
                savePath = obj.str("save_path").orEmpty(),
                isSequential = obj.bool("seq_dl") == true,
                addedAtEpochSec = obj.long("added_on") ?: 0L
            )
        }
    }

    fun parseQbittorrentFiles(rawJson: String): List<RemoteTorrentFile> {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapIndexedNotNull { fallbackIdx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val name = obj.str("name")?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            RemoteTorrentFile(
                index = obj.int("index") ?: fallbackIdx,
                path = name,
                sizeBytes = obj.long("size") ?: 0L,
                progress = obj.double("progress")?.toFloat()?.coerceIn(0f, 1f) ?: 0f,
                priority = RemoteFilePriority.fromQbitCode(obj.int("priority") ?: 1)
            )
        }
    }

    fun parseAria2StatusArray(rawArrayJson: String): List<RemoteTorrentItem> {
        val arr = runCatching { json.parseToJsonElement(rawArrayJson) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            parseAria2TaskObject(obj)
        }
    }

    fun parseAria2TaskObject(obj: JsonObject): RemoteTorrentItem? {
        val gid = obj.str("gid")?.takeIf { it.isNotBlank() } ?: return null
        val total = obj.str("totalLength")?.toLongOrNull() ?: obj.long("totalLength") ?: 0L
        val done = obj.str("completedLength")?.toLongOrNull() ?: obj.long("completedLength") ?: 0L
        val uploaded = obj.str("uploadLength")?.toLongOrNull() ?: obj.long("uploadLength") ?: 0L
        val dlSpeed = obj.str("downloadSpeed")?.toLongOrNull() ?: obj.long("downloadSpeed") ?: 0L
        val ulSpeed = obj.str("uploadSpeed")?.toLongOrNull() ?: obj.long("uploadSpeed") ?: 0L
        val seeders = obj.str("numSeeders")?.toIntOrNull() ?: obj.int("numSeeders") ?: 0
        val peers = obj.str("connections")?.toIntOrNull() ?: obj.int("connections") ?: 0
        val rawStatus = obj.str("status").orEmpty().lowercase()
        val status = when (rawStatus) {
            "active" -> if (total > 0L && done >= total) RemoteTorrentStatus.SEEDING else RemoteTorrentStatus.DOWNLOADING
            "waiting" -> RemoteTorrentStatus.QUEUED
            "paused" -> RemoteTorrentStatus.PAUSED
            "complete" -> RemoteTorrentStatus.COMPLETED
            "error" -> RemoteTorrentStatus.ERROR
            "removed" -> RemoteTorrentStatus.PAUSED
            else -> RemoteTorrentStatus.QUEUED
        }
        val btInfo = obj["bittorrent"] as? JsonObject
        val btName = (btInfo?.get("info") as? JsonObject)?.str("name")
        val firstFilePath = (obj["files"] as? JsonArray)
            ?.firstOrNull()
            ?.let { (it as? JsonObject)?.str("path") }
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
        val progress = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        val eta = if (dlSpeed > 0L && total > done) (total - done) / dlSpeed else null
        val ratio = if (done > 0L) uploaded.toDouble() / done.toDouble() else 0.0

        return RemoteTorrentItem(
            id = gid,
            name = btName ?: firstFilePath ?: "Aria2 Task #$gid",
            serverType = RemoteServerType.ARIA2,
            sizeBytes = total,
            downloadedBytes = done,
            uploadedBytes = uploaded,
            progress = progress,
            downloadSpeedBps = dlSpeed,
            uploadSpeedBps = ulSpeed,
            etaSeconds = eta,
            seeders = seeders,
            leechers = (peers - seeders).coerceAtLeast(0),
            ratio = ratio,
            status = status,
            savePath = obj.str("dir").orEmpty()
        )
    }

    fun parseAria2Files(rawJson: String): List<RemoteTorrentFile> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
        val arr = (root?.get("result") as? JsonArray)
            ?: runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val path = obj.str("path")?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val length = obj.str("length")?.toLongOrNull() ?: obj.long("length") ?: 0L
            val completed = obj.str("completedLength")?.toLongOrNull() ?: obj.long("completedLength") ?: 0L
            val selected = obj.str("selected")?.lowercase() != "false"
            RemoteTorrentFile(
                index = obj.str("index")?.toIntOrNull() ?: (idx + 1),
                path = path,
                sizeBytes = length,
                progress = if (length > 0L) (completed.toFloat() / length.toFloat()).coerceIn(0f, 1f) else 0f,
                priority = if (selected) RemoteFilePriority.NORMAL else RemoteFilePriority.SKIP
            )
        }
    }

    fun parseTorrServeFiles(rawStatJson: String): List<TorrServeFileItem> {
        val obj = runCatching { json.parseToJsonElement(rawStatJson) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val arr = (obj["file_stats"] as? JsonArray) ?: return emptyList()
        return arr.mapIndexedNotNull { idx, el ->
            val f = el as? JsonObject ?: return@mapIndexedNotNull null
            val path = f.str("path")?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            TorrServeFileItem(
                id = f.int("id") ?: (idx + 1),
                path = path,
                sizeBytes = f.long("length") ?: 0L
            )
        }
    }

    private fun mapQbittorrentState(raw: String): RemoteTorrentStatus = when (raw.lowercase()) {
        "downloading", "forceddl" -> RemoteTorrentStatus.DOWNLOADING
        "metadl", "forcedmetadl" -> RemoteTorrentStatus.METADATA
        "uploading", "forcedup", "stalledup" -> RemoteTorrentStatus.SEEDING
        "pauseddl", "pausedup", "stoppeddl", "stoppedup" -> RemoteTorrentStatus.PAUSED
        "queueddl", "queuedup" -> RemoteTorrentStatus.QUEUED
        "checkingdl", "checkingup", "checkingresumedata", "allocating", "moving" -> RemoteTorrentStatus.CHECKING
        "stalleddl" -> RemoteTorrentStatus.STALLED
        "error", "missingfiles" -> RemoteTorrentStatus.ERROR
        "completed" -> RemoteTorrentStatus.COMPLETED
        else -> RemoteTorrentStatus.QUEUED
    }

    private fun JsonObject.str(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull
    private fun JsonObject.long(key: String): Long? = get(key)?.jsonPrimitive?.longOrNull
    private fun JsonObject.int(key: String): Int? = get(key)?.jsonPrimitive?.intOrNull
    private fun JsonObject.double(key: String): Double? = get(key)?.jsonPrimitive?.doubleOrNull
    private fun JsonObject.bool(key: String): Boolean? = get(key)?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
}

/**
 * Exact HTTP API URL builder for TorrServer MatriX (supports instant torrent-to-ExoPlayer streaming).
 */
object TorrServeUrlBuilder {

    const val DEFAULT_BASE_URL = "http://127.0.0.1:8090"

    fun normalizeBaseUrl(raw: String): String {
        val clean = raw.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) clean else "http://$clean"
    }

    fun buildEchoUrl(baseUrl: String): String = "${normalizeBaseUrl(baseUrl)}/echo"

    fun buildStatUrl(baseUrl: String, link: String): String {
        val enc = URLEncoder.encode(link.trim(), StandardCharsets.UTF_8.name())
        return "${normalizeBaseUrl(baseUrl)}/stream/stat?link=$enc&stat"
    }

    fun buildStreamUrl(
        baseUrl: String,
        link: String,
        fileIndex1Based: Int = 1,
        fileName: String = "video.mkv",
        title: String? = null,
        posterUrl: String? = null,
        saveToDb: Boolean = false
    ): String {
        val base = normalizeBaseUrl(baseUrl)
        val safeName = URLEncoder.encode(
            fileName.substringAfterLast('/').replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "video.mkv" },
            StandardCharsets.UTF_8.name()
        )
        val enc: (String) -> String = { URLEncoder.encode(it, StandardCharsets.UTF_8.name()) }
        return buildString {
            append("$base/stream/$safeName?link=${enc(link.trim())}&index=${fileIndex1Based.coerceAtLeast(1)}&play")
            if (saveToDb) append("&save")
            title?.takeIf { it.isNotBlank() }?.let { append("&title=${enc(it)}") }
            posterUrl?.takeIf { it.isNotBlank() }?.let { append("&poster=${enc(it)}") }
        }
    }

    /**
     * Resolves an HTTP/WebDAV stream URL from a remote download server's savePath + torrent file path,
     * given the user's configured media base URL (e.g. `http://192.168.1.50:8080/media`).
     */
    fun buildHttpMediaUrl(mediaBaseUrl: String, relativeFilePath: String): String? {
        val base = normalizeBaseUrl(mediaBaseUrl)
        if (base.isBlank()) return null
        val cleanedPath = relativeFilePath.trim().replace('\\', '/').trimStart('/')
        if (cleanedPath.isBlank() || cleanedPath.contains("..")) return null
        val encodedSegments = cleanedPath.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }
        return "$base/$encodedSegments"
    }
}
