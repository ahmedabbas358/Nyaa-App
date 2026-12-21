package com.aniflow.core.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.common.torrent.ParsedTorrentMetadata
import com.aniflow.core.common.torrent.TorrentMetadataParser
import com.aniflow.core.common.transfer.BatchDispatchPlanner
import com.aniflow.core.common.transfer.BatchPayloadItem
import com.aniflow.core.network.HttpClientFactory
import com.aniflow.core.network.resilience.ResilientNyaaDns
import com.aniflow.core.ui.settings.AppBrokerPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume

/**
 * Metadata for an installed BitTorrent or download manager application.
 */
data class TorrentAppDescriptor(
    val packageName: String,
    val displayName: String,
    val supportsMultiLinkImport: Boolean = false,
    val handlesMagnet: Boolean = true,
    val handlesTorrentFile: Boolean = true,
    val handlesMultiTorrent: Boolean = false,
    val isClipboardBatchDownloader: Boolean = false
)

/**
 * Unified release payload carrying both magnet and .torrent sources cleanly.
 */
data class RelayDispatchItem(
    val title: String,
    val magnetUrl: String? = null,
    val torrentUrl: String? = null,
    val infoHash: String? = null
) {
    val preferredUri: String
        get() = magnetUrl?.takeIf { it.isNotBlank() }
            ?: torrentUrl?.takeIf { it.isNotBlank() }
            ?: infoHash?.takeIf { it.isNotBlank() }?.let { "magnet:?xt=urn:btih:$it" }
            ?: ""
}

/**
 * Pre-fetched and bencode-verified batch payload ready for instant 0ms external client dispatch.
 * Index-keyed maps prevent collisions when multiple anime releases share long/similar titles.
 */
data class PreparedTorrentBatch(
    val contentUris: List<Uri>,
    val filesByTitle: Map<String, File>,
    val synthesizedMagnetsByTitle: Map<String, String>,
    val torrentBytesByUrl: Map<String, ByteArray>,
    val successCount: Int,
    val totalCount: Int,
    val filesByIndex: Map<Int, File> = emptyMap(),
    val synthesizedMagnetsByIndex: Map<Int, String> = emptyMap()
)

/**
 * Result of a verified `.torrent` download + bencode inspection.
 */
data class VerifiedTorrentFileResult(
    val file: File,
    val metadata: ParsedTorrentMetadata
)

/**
 * Result describing the exact transport channel used when dispatching a batch to 1DM or another manager.
 */
enum class BatchDispatchChannel {
    ONE_DM_URL_LIST,
    ONE_DM_DELIMITED,
    INTENT_TEXT,
    TEXT_FILE_STREAM,
    CLIPBOARD_FALLBACK,
    SAVED_TXT_TOO_LARGE,
    FAILED
}

data class BatchDispatchResult(
    val launched: Boolean,
    val channel: BatchDispatchChannel,
    val itemCount: Int,
    val utf8Bytes: Int,
    val message: String
)

/**
 * Universal High-Speed Multi-Download Broker Bridge (v5.1):
 * - Dynamic discovery of ALL installed torrent & download managers on Android 10–16
 * - Official 1DM / 1DM+ / 1DM Lite multi-file Intent API (`url_list`, `url_list_delimited`)
 *   plus Start/Pause All remote service actions (`DownloadServiceExternal`)
 * - Binder-safe byte-budget guards preventing `TransactionTooLargeException` on large anime batches
 * - Hedged mirror racing with proper OkHttp cancellation on timeout
 * - Index-keyed cache files & maps preventing collisions on long/duplicate episode titles
 */
object TorrentClientBridge {

    private val KNOWN_TORRENT_CLIENTS = listOf(
        TorrentAppDescriptor("idm.internet.download.manager.plus", "1DM+", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("idm.internet.download.manager", "1DM", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("idm.internet.download.manager.adm.lite", "1DM Lite", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("idm.internet.download.manager.lite", "1DM Lite", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.dv.adm", "ADM", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.dv.adm.pay", "ADM Pro", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.downloadmanager.adm", "ADM", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.dv.get", "Advanced Download", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.dv.get.pay", "Advanced Download Pro", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("org.freedownloadmanager.fdm", "Free Download Manager", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("org.fdm.android", "FDM Android", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.tachibana.downloader", "Navi Download", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.proninyaroslav.downloader", "Downloader", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("org.proninyaroslav.downloader", "Downloader", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("org.proninyaroslav.libretorrent", "LibreTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.delphicoder.flud", "Flud", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.delphicoder.flud.paid", "Flud Pro", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.biglybt.android.client", "BiglyBT", supportsMultiLinkImport = false),
        TorrentAppDescriptor("intelligems.torrdroid", "TorrDroid", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.frostwire.android", "FrostWire", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.pikcloud.pikpak", "PikPak", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.utorrent.client", "μTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.utorrent.client.pro", "μTorrent Pro", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.bittorrent.client", "BitTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.bittorrent.client.pro", "BitTorrent Pro", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.utorrent.web", "μTorrent Web", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.teevee.torrse", "TorrSE", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.tau.torrse", "TorrSE", supportsMultiLinkImport = false),
        TorrentAppDescriptor("ru.yourok.torrserve", "TorrServe", supportsMultiLinkImport = false),
        TorrentAppDescriptor("hu.tagsoft.ttorrent.lite", "tTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("hu.tagsoft.ttorrent.pro", "tTorrent Pro", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.zeta.torrent", "ZetaTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.teeon.zetatorrent", "ZetaTorrent", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.xunlei.downloadprovider", "Thunder", supportsMultiLinkImport = true, isClipboardBatchDownloader = true),
        TorrentAppDescriptor("com.gianlu.aria2app", "Aria2App", supportsMultiLinkImport = true),
        TorrentAppDescriptor("org.transdroid.full", "Transdrone", supportsMultiLinkImport = false),
        TorrentAppDescriptor("org.transdroid.lite", "Transdrone Lite", supportsMultiLinkImport = false)
    )

    private val FALLBACK_MIRRORS = listOf(
        "https://nyaa.si/",
        "https://nyaa.land/",
        "https://nyaa.net/",
        "https://nyaa.iss.one/"
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var fastestHealthyOrigin: String? = null

    private val okHttpClient by lazy {
        HttpClientFactory.createOkHttpClient(
            connectTimeoutSec = 6,
            readTimeoutSec = 10,
            enableLogging = false
        ).newBuilder()
            .dns(ResilientNyaaDns())
            .build()
    }

    /**
     * Centralized mirror-aware torrent URL builder. Never hardcode `https://nyaa.si` in UI.
     */
    fun buildTorrentUrlForId(context: Context, rawId: String): String {
        val clean = rawId.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
        val base = getActiveMirror(context).trimEnd('/')
        return "$base/download/$clean.torrent"
    }

    fun resolveActiveMirrorUrl(context: Context, rawUrlOrId: String): String =
        resolveAgainstActiveMirror(context, rawUrlOrId)

    /**
     * Resolves any HTTP(S) torrent URL, relative `/download/...` path, or numeric Nyaa ID
     * to a full URL against the active mirror. Returns `null` for magnets or blank strings.
     */
    fun resolveTorrentUrlOrNull(context: Context, rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (trimmed.startsWith("magnet:", ignoreCase = true)) return null
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("/") -> resolveAgainstActiveMirror(context, trimmed)
            trimmed.all(Char::isDigit) -> resolveAgainstActiveMirror(context, "/download/$trimmed.torrent")
            else -> null
        }
    }

    private fun postToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, duration).show()
        }
    }

    /**
     * Always launches external download/torrent apps in their own task with read URI grants
     * so pressing Back cleanly returns straight to NyaaFlow (required for Auto-Next on Return).
     */
    private fun launchIntentSafely(context: Context, intent: Intent): Boolean {
        return try {
            val externalIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(externalIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent): List<android.content.pm.ResolveInfo> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun canPackageHandleMagnet(context: Context, packageName: String): Boolean {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("magnet:?xt=urn:btih:0000000000000000000000000000000000000000"))
            .setPackage(packageName)
        return queryActivitiesCompat(context.packageManager, probe).isNotEmpty()
    }

    fun canPackageHandleTorrentFile(context: Context, packageName: String): Boolean {
        val probeView = Intent(Intent.ACTION_VIEW).setType("application/x-bittorrent").setPackage(packageName)
        val probeSend = Intent(Intent.ACTION_SEND).setType("application/x-bittorrent").setPackage(packageName)
        val pm = context.packageManager
        return queryActivitiesCompat(pm, probeView).isNotEmpty() || queryActivitiesCompat(pm, probeSend).isNotEmpty()
    }

    fun canPackageHandleMultipleTorrents(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        val probeTorrent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/x-bittorrent").setPackage(packageName)
        val probeAny = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").setPackage(packageName)
        return queryActivitiesCompat(pm, probeTorrent).isNotEmpty() ||
            queryActivitiesCompat(pm, probeAny).isNotEmpty()
    }

    fun getInstalledTorrentClients(context: Context): List<TorrentAppDescriptor> {
        val pm = context.packageManager
        val discovered = linkedMapOf<String, TorrentAppDescriptor>()

        for (client in KNOWN_TORRENT_CLIENTS) {
            try {
                pm.getPackageInfo(client.packageName, 0)
                val magnetOk = canPackageHandleMagnet(context, client.packageName)
                val torrentOk = canPackageHandleTorrentFile(context, client.packageName)
                val multiTorrentOk = canPackageHandleMultipleTorrents(context, client.packageName)
                if (magnetOk || torrentOk || multiTorrentOk || client.isClipboardBatchDownloader) {
                    discovered[client.packageName] = client.copy(
                        handlesMagnet = magnetOk,
                        handlesTorrentFile = torrentOk,
                        handlesMultiTorrent = multiTorrentOk
                    )
                }
            } catch (_: Exception) {}
        }

        // Dynamic catch-all discovery for ANY other torrent or download manager on device
        val probeIntents = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("magnet:?xt=urn:btih:0000000000000000000000000000000000000000")),
            Intent(Intent.ACTION_VIEW).setType("application/x-bittorrent"),
            Intent(Intent.ACTION_SEND).setType("application/x-bittorrent"),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/x-bittorrent")
        )
        for (probe in probeIntents) {
            for (info in queryActivitiesCompat(pm, probe)) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (!discovered.containsKey(pkg) && pkg != context.packageName) {
                    val label = info.loadLabel(pm).toString().ifBlank { pkg }
                    val lowerPkg = pkg.lowercase()
                    val isClipboardBatch = lowerPkg.contains("idm") ||
                        lowerPkg.contains("adm") ||
                        lowerPkg.contains("fdm") ||
                        lowerPkg.contains("download")
                    discovered[pkg] = TorrentAppDescriptor(
                        packageName = pkg,
                        displayName = label,
                        supportsMultiLinkImport = isClipboardBatch,
                        handlesMagnet = canPackageHandleMagnet(context, pkg),
                        handlesTorrentFile = canPackageHandleTorrentFile(context, pkg),
                        handlesMultiTorrent = canPackageHandleMultipleTorrents(context, pkg),
                        isClipboardBatchDownloader = isClipboardBatch
                    )
                }
            }
        }

        val installed = discovered.values.toMutableList()

        // Put user's preferred downloader first if installed
        val preferredPkg = runCatching {
            AppBrokerPreferences.getInstance(context).current.preferredClientPackage
        }.getOrDefault("")
        if (preferredPkg.isNotBlank()) {
            val idx = installed.indexOfFirst { it.packageName == preferredPkg }
            if (idx > 0) {
                val pref = installed.removeAt(idx)
                installed.add(0, pref)
            }
        }

        return installed
    }

    fun copyToClipboard(
        context: Context,
        text: String,
        label: String = "NyaaFlow Link",
        toastMessage: String = "Copied to clipboard"
    ) {
        copyToClipboardSafe(context, text, label, toastMessage)
    }

    fun copyToClipboardSafe(
        context: Context,
        text: String,
        label: String = "NyaaFlow Link",
        toastMessage: String = "Copied to clipboard"
    ): Boolean {
        val byteLen = text.toByteArray(StandardCharsets.UTF_8).size
        if (byteLen > BatchDispatchPlanner.MAX_CLIPBOARD_SAFE_BYTES) {
            // Auto-save oversized payload to .txt so nothing crashes with TransactionTooLargeException
            val file = saveRawTextExportFile(context, label.ifBlank { "batch_links" }, text)
            val msg = if (file != null) {
                "Too large for clipboard (${byteLen / 1024} KB) — saved ${file.name} instead"
            } else {
                "Payload too large for clipboard (${byteLen / 1024} KB) — use Export .txt"
            }
            postToast(context, msg, Toast.LENGTH_LONG)
            return false
        }
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText(label, text)
            clipboard?.setPrimaryClip(clip)
            if (toastMessage.isNotBlank()) {
                postToast(context, toastMessage)
            }
            true
        } catch (_: Exception) {
            val file = saveRawTextExportFile(context, label.ifBlank { "batch_links" }, text)
            val msg = if (file != null) {
                "Clipboard limit hit — saved ${file.name}"
            } else {
                "Clipboard failed — use Export .txt"
            }
            postToast(context, msg, Toast.LENGTH_LONG)
            false
        }
    }

    fun copyBatchMagnets(
        context: Context,
        magnets: List<String>,
        compactMode: Boolean = false
    ) {
        val rawClean = magnets.map { it.trim() }.filter { it.isNotBlank() }
        if (rawClean.isEmpty()) {
            postToast(context, "No links to copy")
            return
        }
        val shouldCompact = compactMode || rawClean.size > BatchDispatchPlanner.AUTO_COMPACT_THRESHOLD_ITEMS
        val cleanLinks = rawClean.map { link ->
            when {
                link.startsWith("magnet:?", ignoreCase = true) && shouldCompact ->
                    MagnetBuilder.compactMagnet(link, maxTrackers = 2)
                link.startsWith("magnet:?", ignoreCase = true) ->
                    MagnetBuilder.enrichMagnet(link)
                else -> link
            }
        }
        val joined = cleanLinks.joinToString("\n")
        copyToClipboardSafe(
            context = context,
            text = joined,
            label = "NyaaFlow_Batch_${cleanLinks.size}",
            toastMessage = if (shouldCompact) {
                "Copied ${cleanLinks.size} compact links"
            } else {
                "Copied ${cleanLinks.size} enriched links"
            }
        )
    }

    private fun saveRawTextExportFile(
        context: Context,
        baseName: String,
        content: String
    ): File? {
        return try {
            val safeName = sanitizeFileName(baseName, "batch")
            val fileName = if (safeName.endsWith(".txt")) safeName else "${safeName}_links.txt"
            val outDir = getStorageTargetDir(context, "Batch_Exports")
            val txtFile = File(outDir, fileName).apply { writeText(content) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeToMediaStoreDownloadsSafely(
                    context = context,
                    fileName = fileName,
                    mimeType = "text/plain",
                    subFolder = "Batch_Exports"
                ) { out -> out.write(content.toByteArray(StandardCharsets.UTF_8)) }
            }
            txtFile
        } catch (_: Exception) {
            null
        }
    }

    private fun excludeSelfFromChooser(context: Context, chooser: Intent): Intent {
        val selfComponent = ComponentName(context.packageName, "com.aniflow.MainActivity")
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(selfComponent))
        return chooser
    }

    private fun grantReadPermissionForUris(
        context: Context,
        intent: Intent,
        uris: List<Uri>,
        targetPackage: String?
    ) {
        if (uris.isEmpty()) return
        // Android automatically grants read permission for URIs present in intent.clipData when
        // FLAG_GRANT_READ_URI_PERMISSION is set; avoid N*M Binder IPC storms on large batches.
        if (targetPackage.isNullOrBlank() && uris.size > 8) return
        val targetPackages = if (!targetPackage.isNullOrBlank()) {
            listOf(targetPackage)
        } else {
            queryActivitiesCompat(context.packageManager, intent)
                .mapNotNull { it.activityInfo?.packageName }
                .filter { it != context.packageName }
                .distinct()
        }
        val cappedUris = uris.take(BatchDispatchPlanner.MAX_MULTI_TORRENT_URIS)
        for (pkg in targetPackages) {
            for (uri in cappedUris) {
                runCatching {
                    context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
    }

    fun openMagnetInApp(
        context: Context,
        magnetUri: String,
        targetPackage: String? = null,
        title: String? = null
    ): Boolean {
        val trimmed = magnetUri.trim()
        if (trimmed.isBlank()) {
            postToast(context, "No link available")
            return false
        }
        val resolvedUri = if (trimmed.startsWith("magnet:?", ignoreCase = true)) {
            MagnetBuilder.enrichMagnet(trimmed, title)
        } else {
            resolveAgainstActiveMirror(context, trimmed)
        }

        val uri = Uri.parse(resolvedUri)
        if (!targetPackage.isNullOrBlank()) {
            if (canPackageHandleMagnet(context, targetPackage)) {
                val explicitIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(targetPackage)
                }
                if (launchIntentSafely(context, explicitIntent)) {
                    return true
                }
            }
            // Fallback for downloaders that accept links via ACTION_SEND (text/plain) rather than magnet: VIEW
            val sendFallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, resolvedUri)
                if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                setPackage(targetPackage)
            }
            if (launchIntentSafely(context, sendFallback)) {
                return true
            }
            return false
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, uri)
        val chooser = excludeSelfFromChooser(
            context,
            Intent.createChooser(viewIntent, title ?: "Open in Download / Torrent App")
        )
        if (launchIntentSafely(context, chooser)) {
            return true
        }
        copyToClipboard(
            context = context,
            text = resolvedUri,
            toastMessage = "No torrent client found — link copied to clipboard."
        )
        return false
    }

    fun openSystemChooserForLink(
        context: Context,
        magnetUri: String? = null,
        torrentUrl: String? = null,
        title: String? = null
    ): Boolean {
        val cleanMagnet = magnetUri?.trim()?.takeIf { it.isNotBlank() }
        if (cleanMagnet != null) {
            return openMagnetInApp(context, cleanMagnet, targetPackage = null, title = title)
        }
        val cleanTorrent = torrentUrl?.trim()?.takeIf { it.isNotBlank() }
        if (cleanTorrent != null) {
            downloadTorrentFileDirectly(
                context = context,
                torrentUrl = cleanTorrent,
                title = title ?: "release",
                openAfterDownload = true,
                targetPackage = null
            )
            return true
        }
        return false
    }

    suspend fun fetchVerifyAndOpenTorrent(
        context: Context,
        torrentUrl: String,
        title: String,
        targetPackage: String? = null
    ): Pair<Boolean, String> {
        val safeTitle = sanitizeFileName(title, "release")
        val verified = fetchAndVerifyTorrent(context, torrentUrl, "$safeTitle.torrent")
            ?: return false to "Could not download or verify .torrent (try switching mirror)."
        val file = verified.file
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToMediaStoreDownloadsSafely(
                context = context,
                fileName = file.name,
                mimeType = "application/x-bittorrent",
                subFolder = ""
            ) { out ->
                file.inputStream().use { it.copyTo(out) }
            }
        }
        val opened = withContext(Dispatchers.Main) {
            openTorrentFileInExternalApp(context, file, targetPackage)
        }
        return if (opened) {
            true to "Sent ${file.name} (${verified.metadata.files.size} file${if (verified.metadata.files.size == 1) "" else "s"})"
        } else {
            false to "Saved ${file.name} — no external app accepted .torrent"
        }
    }

    fun openInExternalTorrentClient(
        context: Context,
        magnetUri: String?,
        title: String?
    ): Boolean = openInExternalTorrentClient(context = context, magnetUri = magnetUri, torrentUrl = null, title = title)

    fun openInExternalTorrentClient(
        context: Context,
        magnetUri: String? = null,
        torrentUrl: String? = null,
        title: String? = null,
        targetPackage: String? = null
    ): Boolean {
        val cleanMagnet = magnetUri?.trim()?.takeIf { it.isNotBlank() }
        val cleanTorrentUrl = torrentUrl?.trim()?.takeIf { it.isNotBlank() }

        if (cleanMagnet != null) {
            return openMagnetInApp(context, cleanMagnet, targetPackage, title)
        }

        if (cleanTorrentUrl != null) {
            downloadTorrentFileDirectly(
                context = context,
                torrentUrl = cleanTorrentUrl,
                title = title ?: "release",
                openAfterDownload = true,
                targetPackage = targetPackage
            )
            return true
        }

        postToast(context, "Neither magnet link nor .torrent URL is available")
        return false
    }

    fun downloadTorrentFile(
        context: Context,
        torrentUrl: String,
        title: String,
        openAfterDownload: Boolean = false,
        onComplete: ((File?) -> Unit)? = null
    ) = downloadTorrentFileDirectly(context, torrentUrl, title, openAfterDownload, onComplete)

    private fun getStorageTargetDir(context: Context, subFolder: String = ""): File {
        val relPath = if (subFolder.isNotBlank()) "NyaaFlow/Torrents/$subFolder" else "NyaaFlow/Torrents"
        val appExtDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val targetDir = File(appExtDir, relPath)
        if (!targetDir.exists()) targetDir.mkdirs()
        return targetDir
    }

    private fun getRelayCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "relay_torrents")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun writeToMediaStoreDownloadsSafely(
        context: Context,
        fileName: String,
        mimeType: String,
        subFolder: String,
        writeBlock: (java.io.OutputStream) -> Unit
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            val relativePath = if (subFolder.isNotBlank()) {
                "${Environment.DIRECTORY_DOWNLOADS}/NyaaFlow/Torrents/$subFolder"
            } else {
                "${Environment.DIRECTORY_DOWNLOADS}/NyaaFlow/Torrents"
            }
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use(writeBlock)
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }

    fun downloadTorrentFileDirectly(
        context: Context,
        torrentUrl: String,
        title: String,
        openAfterDownload: Boolean = false,
        onComplete: ((File?) -> Unit)? = null,
        targetPackage: String? = null
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                postToast(context, "Downloading & verifying .torrent…")
                val safeTitle = sanitizeFileName(title)
                val verified = fetchAndVerifyTorrent(context, torrentUrl, "$safeTitle.torrent")
                if (verified != null) {
                    val file = verified.file
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        writeToMediaStoreDownloadsSafely(
                            context = context,
                            fileName = file.name,
                            mimeType = "application/x-bittorrent",
                            subFolder = ""
                        ) { out ->
                            file.inputStream().use { it.copyTo(out) }
                        }
                    }
                    postToast(
                        context,
                        "Verified (${verified.metadata.files.size} file${if (verified.metadata.files.size == 1) "" else "s"}): ${file.name}",
                        Toast.LENGTH_LONG
                    )
                    if (openAfterDownload) {
                        openTorrentFileInExternalApp(context, file, targetPackage)
                    }
                    mainHandler.post { onComplete?.invoke(file) }
                } else {
                    postToast(context, "Failed or blocked .torrent response — try Web Portal or Magnet.", Toast.LENGTH_LONG)
                    mainHandler.post { onComplete?.invoke(null) }
                }
            } catch (e: Exception) {
                postToast(context, "Download failed: ${e.message}")
                mainHandler.post { onComplete?.invoke(null) }
            }
        }
    }

    /**
     * Saves already pre-fetched `.torrent` files directly into Downloads/NyaaFlow/Torrents/<folder>/
     * (Watch Folder friendly for Flud, LibreTorrent, BiglyBT, qBittorrent) with zero re-downloads.
     */
    suspend fun savePreparedTorrentsToDownloads(
        context: Context,
        batch: PreparedTorrentBatch,
        subFolderName: String
    ): Int = withContext(Dispatchers.IO) {
        val safeSubFolder = sanitizeFileName(subFolderName, "Batch")
        val targetDir = getStorageTargetDir(context, safeSubFolder)
        var saved = 0
        for ((_, file) in batch.filesByTitle) {
            if (!file.exists()) continue
            runCatching {
                val dest = File(targetDir, file.name)
                if (dest.absolutePath != file.absolutePath) {
                    file.copyTo(dest, overwrite = true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    writeToMediaStoreDownloadsSafely(
                        context = context,
                        fileName = file.name,
                        mimeType = "application/x-bittorrent",
                        subFolder = safeSubFolder
                    ) { out -> file.inputStream().use { it.copyTo(out) } }
                }
                saved++
            }
        }
        saved
    }

    /**
     * Packages pre-fetched verified `.torrent` files into a single `.zip` archive, saves to Downloads,
     * and opens the Android share sheet for easy handoff to desktop/NAS/other apps.
     */
    suspend fun exportBatchTorrentsAsZip(
        context: Context,
        batch: PreparedTorrentBatch,
        batchTitle: String
    ): File? = withContext(Dispatchers.IO) {
        val validFiles = batch.filesByTitle.values.filter { it.exists() }.distinctBy { it.name }
        if (validFiles.isEmpty()) return@withContext null
        try {
            val safeTitle = sanitizeFileName(batchTitle, "torrents")
            val zipName = "${safeTitle}_torrents.zip"
            val outDir = getStorageTargetDir(context, "Batch_Exports")
            val zipFile = File(outDir, zipName)

            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                val usedNames = mutableSetOf<String>()
                for (file in validFiles) {
                    var entryName = file.name
                    var suffix = 2
                    while (!usedNames.add(entryName)) {
                        entryName = "${file.nameWithoutExtension}_$suffix.torrent"
                        suffix++
                    }
                    zos.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeToMediaStoreDownloadsSafely(
                    context = context,
                    fileName = zipName,
                    mimeType = "application/zip",
                    subFolder = "Batch_Exports"
                ) { out -> zipFile.inputStream().use { it.copyTo(out) } }
            }

            postToast(context, "Created $zipName (${validFiles.size} .torrents)")
            withContext(Dispatchers.Main) {
                shareFile(context, zipFile, "application/zip", "Share .torrent Pack ($zipName)")
            }
            zipFile
        } catch (e: Exception) {
            postToast(context, "ZIP export failed: ${e.message}")
            null
        }
    }

    fun batchDownloadTorrentFiles(
        context: Context,
        items: List<Pair<String, String>>,
        destinationSubFolder: String = "",
        subfolderName: String = destinationSubFolder,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
        onFinished: (successCount: Int) -> Unit = {}
    ) {
        if (items.isEmpty()) return
        val folder = if (subfolderName.isNotBlank()) subfolderName else destinationSubFolder
        val concurrency = runCatching {
            AppBrokerPreferences.getInstance(context).current.maxConcurrentRelays
        }.getOrDefault(4).coerceIn(2, 6)

        CoroutineScope(Dispatchers.IO).launch {
            val total = items.size
            val safeSubFolder = sanitizeFileName(folder, "Batch")
            postToast(context, "Downloading & verifying $total .torrent files…")

            val semaphore = Semaphore(concurrency)
            val completedCounter = java.util.concurrent.atomic.AtomicInteger(0)
            val successCounter = java.util.concurrent.atomic.AtomicInteger(0)

            items.mapIndexed { idx, (title, url) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val safeTitle = sanitizeFileName(title, "ep_${idx + 1}")
                        val verified = fetchAndVerifyTorrent(context, url, "$safeTitle.torrent", safeSubFolder)
                        if (verified != null) {
                            successCounter.incrementAndGet()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                writeToMediaStoreDownloadsSafely(
                                    context = context,
                                    fileName = verified.file.name,
                                    mimeType = "application/x-bittorrent",
                                    subFolder = safeSubFolder
                                ) { out -> verified.file.inputStream().use { it.copyTo(out) } }
                            }
                        }
                        val done = completedCounter.incrementAndGet()
                        mainHandler.post { onProgress(done, total) }
                    }
                }
            }.awaitAll()

            val success = successCounter.get()
            postToast(context, "Saved $success/$total verified .torrent files", Toast.LENGTH_LONG)
            mainHandler.post { onFinished(success) }
        }
    }

    /**
     * High-speed parallel pre-fetcher that downloads, validates bencode integrity via hedged mirror racing,
     * caches on disk for instant 0ms replay, and synthesizes enriched magnet URIs from infoHashes + trackers.
     */
    suspend fun prepareAllTorrentsForBatch(
        context: Context,
        items: List<RelayDispatchItem>,
        maxConcurrency: Int = 6,
        onProgress: (completed: Int, total: Int, currentTitle: String) -> Unit = { _, _, _ -> }
    ): PreparedTorrentBatch {
        if (items.isEmpty()) {
            return PreparedTorrentBatch(emptyList(), emptyMap(), emptyMap(), emptyMap(), 0, 0)
        }
        val cacheDir = getRelayCacheDir(context)
        val concurrency = maxConcurrency.coerceIn(2, 6)
        val semaphore = Semaphore(concurrency)
        val completedCount = java.util.concurrent.atomic.AtomicInteger(0)

        data class ItemOutcome(
            val index: Int,
            val uri: Uri?,
            val filePair: Pair<String, File>?,
            val magnetPair: Pair<String, String>?,
            val payloadPair: Pair<String, ByteArray>?
        )

        val outcomes = coroutineScope {
            items.mapIndexed { idx, item ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val rawTorrent = item.torrentUrl?.trim()
                            ?: item.preferredUri.takeIf { !it.startsWith("magnet:", ignoreCase = true) }
                        val resolvedTorrentUrl = rawTorrent?.let { raw ->
                            when {
                                raw.startsWith("http", ignoreCase = true) -> raw
                                raw.all(Char::isDigit) && raw.isNotEmpty() -> resolveAgainstActiveMirror(context, "/download/$raw.torrent")
                                raw.startsWith("/") -> resolveAgainstActiveMirror(context, raw)
                                else -> null
                            }
                        }

                        var contentUri: Uri? = null
                        var filePair: Pair<String, File>? = null
                        var magnetPair: Pair<String, String>? = null
                        var payloadPair: Pair<String, ByteArray>? = null

                        if (resolvedTorrentUrl != null) {
                            val verified = fetchTorrentBytesVerified(context, resolvedTorrentUrl)
                            if (verified != null) {
                                val (bytes, meta) = verified
                                val shortHash = meta.infoHash.take(8).ifBlank { idx.toString() }
                                val fileName = "${idx + 1}_${shortHash}_${sanitizeFileName(item.title, "ep_${idx + 1}").take(80)}.torrent"
                                val outFile = File(cacheDir, fileName)
                                FileOutputStream(outFile).use { it.write(bytes) }
                                contentUri = runCatching {
                                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                                }.getOrNull()
                                filePair = item.title to outFile
                                payloadPair = resolvedTorrentUrl to bytes
                                if (meta.infoHash.isNotBlank()) {
                                    val magnet = MagnetBuilder.buildEnrichedMagnet(
                                        infoHash = meta.infoHash,
                                        title = item.title,
                                        extraTrackers = meta.trackers
                                    )
                                    magnetPair = item.title to magnet
                                }
                            }
                        }

                        if (magnetPair == null && !item.magnetUrl.isNullOrBlank()) {
                            magnetPair = item.title to MagnetBuilder.enrichMagnet(item.magnetUrl, item.title)
                        }

                        val done = completedCount.incrementAndGet()
                        mainHandler.post { onProgress(done, items.size, item.title) }
                        ItemOutcome(idx, contentUri, filePair, magnetPair, payloadPair)
                    }
                }
            }.awaitAll()
        }

        val uris = outcomes.mapNotNull { it.uri }
        val filesMap = outcomes.mapNotNull { it.filePair }.toMap()
        val magnetsMap = outcomes.mapNotNull { it.magnetPair }.toMap()
        val payloadsMap = outcomes.mapNotNull { it.payloadPair }.toMap()
        val filesByIndex = outcomes.mapNotNull { out -> out.filePair?.let { out.index to it.second } }.toMap()
        val magnetsByIndex = outcomes.mapNotNull { out -> out.magnetPair?.let { out.index to it.second } }.toMap()

        return PreparedTorrentBatch(
            contentUris = uris,
            filesByTitle = filesMap,
            synthesizedMagnetsByTitle = magnetsMap,
            torrentBytesByUrl = payloadsMap,
            successCount = maxOf(uris.size, magnetsByIndex.size),
            totalCount = items.size,
            filesByIndex = filesByIndex,
            synthesizedMagnetsByIndex = magnetsByIndex
        )
    }

    /**
     * Dispatches pre-fetched `.torrent` URIs via `ACTION_SEND_MULTIPLE` cleanly.
     * Enforces a safe URI cap when sending directly so Android Binder never drops the Intent.
     */
    fun dispatchPreparedTorrentsToClient(
        context: Context,
        uris: List<Uri>,
        targetPackage: String? = null
    ): Boolean {
        if (uris.isEmpty()) return false
        val uriList = ArrayList(uris.take(BatchDispatchPlanner.MAX_MULTI_TORRENT_URIS))
        val mimeCandidates = if (!targetPackage.isNullOrBlank()) {
            listOf("application/x-bittorrent", "*/*")
        } else {
            listOf("application/x-bittorrent")
        }
        for (mime in mimeCandidates) {
            val clip = ClipData.newUri(context.contentResolver, "Torrents", uriList.first()).apply {
                uriList.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriList)
                clipData = clip
                if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            grantReadPermissionForUris(context, intent, uriList, targetPackage)
            val launched = if (!targetPackage.isNullOrBlank()) {
                launchIntentSafely(context, intent)
            } else {
                val chooser = excludeSelfFromChooser(
                    context,
                    Intent.createChooser(intent, "Send ${uriList.size} Torrents").apply {
                        clipData = clip
                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                )
                launchIntentSafely(context, chooser)
            }
            if (launched) return true
        }
        return false
    }

    fun is1dmPackage(packageName: String?): Boolean = BatchDispatchPlanner.is1dmPackage(packageName)

    /**
     * Formats [RelayDispatchItem] entries into compact or enriched URI pairs ready for 1DM/ADM/FDM.
     */
    fun buildDispatchPayloadItems(
        context: Context,
        items: List<RelayDispatchItem>,
        compactMode: Boolean
    ): List<BatchPayloadItem> {
        return items.mapIndexedNotNull { idx, item ->
            val mag = item.magnetUrl?.takeIf { it.isNotBlank() }
            val uri = when {
                mag != null && compactMode -> MagnetBuilder.compactMagnet(mag, fallbackTitle = item.title, maxTrackers = 2)
                mag != null -> MagnetBuilder.enrichMagnet(mag, item.title)
                else -> item.torrentUrl?.takeIf { it.isNotBlank() }?.let { resolveAgainstActiveMirror(context, it) }
            }
            if (uri.isNullOrBlank()) null else BatchPayloadItem(item.title, uri, sourceIndex = idx)
        }
    }

    /**
     * Official 1DM / 1DM+ / 1DM Lite batch dispatcher with 5-tier guaranteed delivery:
     * 1. `idm.internet.download.manager.Downloader` with `url_list` + optional `url_list.filename` (v157+)
     * 2. Same component with `url_list_delimited` + `url_list_delimited.delimiter` (v10210+/30210+)
     * 3. `ACTION_SEND` `text/plain` (only when under Binder safe byte budget!)
     * 4. Clean 1-URI-per-line `.txt` file via `EXTRA_STREAM` (zero Binder limit, 500+ links!)
     * 5. Byte-guarded Clipboard copy (or auto-saved `.txt` export if > 110 KB)
     */
    fun dispatchBatchTo1dm(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String,
        batchTitle: String,
        compactMode: Boolean = true
    ): BatchDispatchResult {
        if (items.isEmpty()) {
            return BatchDispatchResult(false, BatchDispatchChannel.FAILED, 0, 0, "Empty batch")
        }
        val initialPayload = buildDispatchPayloadItems(context, items, compactMode = compactMode)
        if (initialPayload.isEmpty()) {
            return BatchDispatchResult(false, BatchDispatchChannel.FAILED, 0, 0, "No valid links")
        }
        val initialBytes = BatchDispatchPlanner.measureUtf8Bytes(initialPayload.map { it.uri })
        // Auto-compact if enriched payload exceeds Binder threshold
        val useCompact = compactMode || initialBytes > BatchDispatchPlanner.AUTO_COMPACT_THRESHOLD_BYTES
        val payloadItems = if (useCompact && !compactMode) {
            buildDispatchPayloadItems(context, items, compactMode = true)
        } else {
            initialPayload
        }
        val urls = payloadItems.map { it.uri }
        val hasHttpUrls = urls.any { !it.startsWith("magnet:", ignoreCase = true) }
        val names = if (hasHttpUrls) {
            payloadItems.map { item ->
                val base = sanitizeFileName(item.title, "anime_release").take(76)
                if (!item.uri.startsWith("magnet:", ignoreCase = true) && !base.endsWith(".torrent", ignoreCase = true)) {
                    "$base.torrent"
                } else {
                    base
                }
            }
        } else {
            emptyList()
        }
        val joined = urls.joinToString("\n")
        val utf8Bytes = joined.toByteArray(StandardCharsets.UTF_8).size
        val filenameOverhead = names.sumOf { it.toByteArray(StandardCharsets.UTF_8).size }
        val totalIntentBytes = utf8Bytes + filenameOverhead

        // Always keep clipboard synced when under safe ceiling for easy manual paste fallback
        if (utf8Bytes <= BatchDispatchPlanner.MAX_CLIPBOARD_SAFE_BYTES) {
            copyToClipboardSafe(
                context = context,
                text = joined,
                label = "NyaaFlow_1DM_${payloadItems.size}",
                toastMessage = ""
            )
        }

        val downloaderComponent = ComponentName(targetPackage, "idm.internet.download.manager.Downloader")

        // Tier 1 & 2: Official 1DM Multi-File API (headroom includes filenames so planned chunks stay in Tier 1!)
        if (totalIntentBytes <= BatchDispatchPlanner.ONE_DM_MAX_URL_LIST_BYTES) {
            val urlListIntent = Intent(Intent.ACTION_VIEW, Uri.parse(urls.first())).apply {
                component = downloaderComponent
                putExtra("url_list", urls.toTypedArray())
                if (hasHttpUrls) {
                    putExtra("url_list.filename", names.toTypedArray())
                }
                putExtra("secure_uri", true)
                putExtra("hide_browser_option", true)
            }
            if (launchIntentSafely(context, urlListIntent)) {
                val msg = "Sent ${payloadItems.size} links to 1DM (${utf8Bytes / 1024} KB • url_list)"
                postToast(context, msg)
                return BatchDispatchResult(true, BatchDispatchChannel.ONE_DM_URL_LIST, payloadItems.size, utf8Bytes, msg)
            }

            val delimitedIntent = Intent(Intent.ACTION_VIEW, Uri.parse(urls.first())).apply {
                component = downloaderComponent
                putExtra("url_list_delimited", joined)
                putExtra("url_list_delimited.delimiter", "\n")
                if (hasHttpUrls) {
                    putExtra("url_list_delimited.filename", names.joinToString("\n"))
                }
                putExtra("secure_uri", true)
            }
            if (launchIntentSafely(context, delimitedIntent)) {
                val msg = "Sent ${payloadItems.size} links to 1DM (${utf8Bytes / 1024} KB • batch)"
                postToast(context, msg)
                return BatchDispatchResult(true, BatchDispatchChannel.ONE_DM_DELIMITED, payloadItems.size, utf8Bytes, msg)
            }
        }

        // Tier 3: ACTION_SEND text/plain (strictly guarded by Binder byte budget)
        if (utf8Bytes <= BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES) {
            val textIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, batchTitle)
                putExtra(Intent.EXTRA_TEXT, joined)
                setPackage(targetPackage)
            }
            if (launchIntentSafely(context, textIntent)) {
                val msg = "Sent ${payloadItems.size} links to 1DM (copied too)"
                postToast(context, msg)
                return BatchDispatchResult(true, BatchDispatchChannel.INTENT_TEXT, payloadItems.size, utf8Bytes, msg)
            }
        }

        // Tier 4: Unlimited-size clean .txt stream (prevents TransactionTooLargeException on 100-500+ anime!)
        val txtFile = saveAndShareCleanBatchTextFile(
            context = context,
            batchTitle = batchTitle,
            items = items,
            targetPackage = targetPackage,
            compactMode = useCompact
        )
        if (txtFile != null) {
            val msg = "Batch too large for direct Intent (${utf8Bytes / 1024} KB) — exported ${txtFile.name} (${payloadItems.size} links)"
            return BatchDispatchResult(true, BatchDispatchChannel.TEXT_FILE_STREAM, payloadItems.size, utf8Bytes, msg)
        }

        // Tier 5: Clipboard fallback (auto-saves file if > 110 KB)
        val copied = copyToClipboardSafe(
            context = context,
            text = joined,
            label = "NyaaFlow_1DM_${payloadItems.size}",
            toastMessage = "Copied ${payloadItems.size} links — open 1DM & paste"
        )
        return if (copied) {
            val launch = context.packageManager.getLaunchIntentForPackage(targetPackage)
            val opened = launch != null && launchIntentSafely(context, launch)
            BatchDispatchResult(
                launched = opened,
                channel = BatchDispatchChannel.CLIPBOARD_FALLBACK,
                itemCount = payloadItems.size,
                utf8Bytes = utf8Bytes,
                message = "Copied ${payloadItems.size} links — paste in 1DM"
            )
        } else {
            BatchDispatchResult(
                launched = false,
                channel = BatchDispatchChannel.SAVED_TXT_TOO_LARGE,
                itemCount = payloadItems.size,
                utf8Bytes = utf8Bytes,
                message = "Saved .txt file for ${payloadItems.size} links (exceeded clipboard limit)"
            )
        }
    }

    /**
     * Triggers 1DM's official `action_start_all` remote service (v20262+/30262+ `DownloadServiceExternal`,
     * falling back to legacy `DownloadService` for older builds & 1DM Lite).
     */
    fun trigger1dmStartAll(context: Context, packageName: String): Boolean {
        return send1dmServiceCommand(context, packageName, "$packageName:action_start_all", "1DM: Start All sent")
    }

    /**
     * Triggers 1DM's official `action_pause_all` remote service.
     */
    fun trigger1dmPauseAll(context: Context, packageName: String): Boolean {
        return send1dmServiceCommand(context, packageName, "$packageName:action_pause_all", "1DM: Pause All sent")
    }

    private fun send1dmServiceCommand(
        context: Context,
        packageName: String,
        action: String,
        successToast: String
    ): Boolean {
        if (!is1dmPackage(packageName)) return false
        val serviceCandidates = if (packageName.endsWith(".lite")) {
            listOf("idm.internet.download.manager.DownloadService", "idm.internet.download.manager.DownloadServiceExternal")
        } else {
            listOf("idm.internet.download.manager.DownloadServiceExternal", "idm.internet.download.manager.DownloadService")
        }
        for (serviceClass in serviceCandidates) {
            val intent = Intent(action).apply {
                component = ComponentName(packageName, serviceClass)
            }
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrDefault(false)
            if (started) {
                postToast(context, successToast)
                return true
            }
        }
        postToast(context, "Could not reach 1DM background service")
        return false
    }

    /**
     * Sends multiple links safely to any downloader app:
     * - Uses official 1DM multi-file Intent API when targeting 1DM / 1DM+ / 1DM Lite
     * - Auto-compacts large magnet batches to prevent Binder overflow
     * - Falls back cleanly to `.txt` `EXTRA_STREAM` when payload exceeds 28 KB
     */
    fun sendMultiLinksTextToApp(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String?,
        batchTitle: String,
        compactMode: Boolean = false
    ): Boolean {
        if (items.isEmpty()) return false
        if (is1dmPackage(targetPackage) && !targetPackage.isNullOrBlank()) {
            return dispatchBatchTo1dm(
                context = context,
                items = items,
                targetPackage = targetPackage,
                batchTitle = batchTitle,
                compactMode = compactMode
            ).launched
        }

        val initial = buildDispatchPayloadItems(context, items, compactMode = compactMode)
        if (initial.isEmpty()) return false
        val initialBytes = BatchDispatchPlanner.measureUtf8Bytes(initial.map { it.uri })
        val useCompact = compactMode || initialBytes > BatchDispatchPlanner.AUTO_COMPACT_THRESHOLD_BYTES
        val finalItems = if (useCompact && !compactMode) {
            buildDispatchPayloadItems(context, items, compactMode = true)
        } else {
            initial
        }
        val payload = finalItems.joinToString("\n") { it.uri }
        val payloadBytes = payload.toByteArray(StandardCharsets.UTF_8).size

        if (payloadBytes > BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES) {
            return saveAndShareCleanBatchTextFile(
                context = context,
                batchTitle = batchTitle,
                items = items,
                targetPackage = targetPackage,
                compactMode = useCompact
            ) != null
        }

        copyToClipboardSafe(
            context = context,
            text = payload,
            label = "NyaaFlow_Batch_${finalItems.size}",
            toastMessage = "Copied ${finalItems.size} links"
        )

        val textOnlyIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, batchTitle)
            putExtra(Intent.EXTRA_TEXT, payload)
        }

        if (!targetPackage.isNullOrBlank()) {
            textOnlyIntent.setPackage(targetPackage)
            if (launchIntentSafely(context, textOnlyIntent)) {
                return true
            }
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
            return launchIntent != null && launchIntentSafely(context, launchIntent)
        } else {
            val chooser = excludeSelfFromChooser(
                context,
                Intent.createChooser(textOnlyIntent, "Send ${finalItems.size} Links")
            )
            return launchIntentSafely(context, chooser)
        }
    }

    /**
     * Copies clean newline-separated links (safely byte-guarded!) and opens the target app cleanly.
     */
    fun copyLinksAndOpenApp(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String?,
        batchTitle: String,
        compactMode: Boolean = false
    ): Boolean {
        if (items.isEmpty()) return false
        val initial = buildDispatchPayloadItems(context, items, compactMode = compactMode)
        if (initial.isEmpty()) return false
        val useCompact = compactMode || initial.size > BatchDispatchPlanner.AUTO_COMPACT_THRESHOLD_ITEMS
        val finalItems = if (useCompact && !compactMode) {
            buildDispatchPayloadItems(context, items, compactMode = true)
        } else initial
        val payload = finalItems.joinToString("\n") { it.uri }
        val payloadBytes = payload.toByteArray(StandardCharsets.UTF_8).size
        if (payloadBytes > BatchDispatchPlanner.MAX_CLIPBOARD_SAFE_BYTES) {
            return saveAndShareCleanBatchTextFile(
                context = context,
                batchTitle = batchTitle,
                items = items,
                targetPackage = targetPackage,
                compactMode = true
            ) != null
        }

        copyToClipboardSafe(
            context = context,
            text = payload,
            label = "NyaaFlow_Batch_${finalItems.size}",
            toastMessage = "Copied ${finalItems.size} links — paste in target app"
        )

        if (!targetPackage.isNullOrBlank()) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
            if (launchIntent != null && launchIntentSafely(context, launchIntent)) {
                return true
            }
            if (payloadBytes <= BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES) {
                val textOnlyIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, batchTitle)
                    putExtra(Intent.EXTRA_TEXT, payload)
                    setPackage(targetPackage)
                }
                return launchIntentSafely(context, textOnlyIntent)
            }
            return false
        } else {
            return if (payloadBytes <= BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES) {
                val textOnlyIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, batchTitle)
                    putExtra(Intent.EXTRA_TEXT, payload)
                }
                val chooser = excludeSelfFromChooser(
                    context,
                    Intent.createChooser(textOnlyIntent, "Send ${finalItems.size} Links")
                )
                launchIntentSafely(context, chooser)
            } else {
                saveAndShareCleanBatchTextFile(context, batchTitle, items, null, compactMode = true) != null
            }
        }
    }

    /**
     * Writes a clean 1-URI-per-line `.txt` file (NO `#` comment lines) to Downloads/NyaaFlow/Batch_Exports
     * and shares via ACTION_SEND with EXTRA_STREAM ONLY (clean for 1DM/ADM/FDM "Import from file", zero Binder cap!).
     */
    fun saveAndShareCleanBatchTextFile(
        context: Context,
        batchTitle: String,
        items: List<RelayDispatchItem>,
        targetPackage: String? = null,
        compactMode: Boolean = false
    ): File? {
        if (items.isEmpty()) return null
        return try {
            val payloadItems = buildDispatchPayloadItems(context, items, compactMode = compactMode)
            if (payloadItems.isEmpty()) return null
            val payload = payloadItems.joinToString("\n") { it.uri }
            val safeName = sanitizeFileName(batchTitle, "batch")
            val fileName = "${safeName}_links.txt"
            val outDir = getStorageTargetDir(context, "Batch_Exports")
            val txtFile = File(outDir, fileName).apply { writeText(payload) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeToMediaStoreDownloadsSafely(
                    context = context,
                    fileName = fileName,
                    mimeType = "text/plain",
                    subFolder = "Batch_Exports"
                ) { out -> out.write(payload.toByteArray(StandardCharsets.UTF_8)) }
            }

            val txtUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", txtFile)
            val streamIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, txtUri)
                clipData = ClipData.newUri(context.contentResolver, fileName, txtUri)
                if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            grantReadPermissionForUris(context, streamIntent, listOf(txtUri), targetPackage)
            val launched = if (!targetPackage.isNullOrBlank()) {
                launchIntentSafely(context, streamIntent)
            } else false
            if (!launched) {
                val chooser = excludeSelfFromChooser(
                    context,
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, txtUri)
                            clipData = ClipData.newUri(context.contentResolver, fileName, txtUri)
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        },
                        "Import $fileName (${payloadItems.size} links)"
                    ).apply { flags = Intent.FLAG_GRANT_READ_URI_PERMISSION }
                )
                launchIntentSafely(context, chooser)
            }
            postToast(context, "Saved $fileName (${payloadItems.size} links)")
            txtFile
        } catch (e: Exception) {
            postToast(context, "Failed exporting .txt: ${e.message}")
            null
        }
    }

    /**
     * Backward-compatible wrapper delegating cleanly to `copyLinksAndOpenApp`.
     */
    fun dispatchBatchTextFileToClient(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String?,
        batchTitle: String
    ): Boolean = copyLinksAndOpenApp(context, items, targetPackage, batchTitle)

    fun launchTargetAppClipboardBatch(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String?,
        batchTitle: String
    ): Boolean = dispatchBatchTextFileToClient(context, items, targetPackage, batchTitle)

    suspend fun dispatchBatchViaTorrentFiles(
        context: Context,
        items: List<Pair<String, String>>,
        targetPackage: String? = null,
        onProgress: (completed: Int, total: Int, currentTitle: String) -> Unit = { _, _, _ -> }
    ): Pair<Int, Int> {
        if (items.isEmpty()) return 0 to 0
        val dispatchItems = items.map { (t, link) ->
            val clean = link.trim()
            if (clean.startsWith("magnet:", ignoreCase = true)) {
                RelayDispatchItem(title = t, magnetUrl = clean)
            } else {
                RelayDispatchItem(title = t, torrentUrl = clean)
            }
        }
        val concurrency = runCatching {
            AppBrokerPreferences.getInstance(context).current.maxConcurrentRelays
        }.getOrDefault(4)

        val prepared = prepareAllTorrentsForBatch(
            context = context,
            items = dispatchItems,
            maxConcurrency = concurrency,
            onProgress = onProgress
        )

        if (prepared.contentUris.isNotEmpty()) {
            val launchedMulti = withContext(Dispatchers.Main) {
                dispatchPreparedTorrentsToClient(context, prepared.contentUris, targetPackage)
            }
            if (launchedMulti) {
                return prepared.contentUris.size to items.size
            }
            val magnets = prepared.synthesizedMagnetsByTitle.values.toList()
            if (magnets.isNotEmpty()) {
                copyBatchMagnets(context, magnets)
            }
        }
        return 0 to items.size
    }

    suspend fun fetchAndVerifyTorrent(
        context: Context,
        torrentUrl: String,
        fileName: String,
        subFolder: String = ""
    ): VerifiedTorrentFileResult? = withContext(Dispatchers.IO) {
        val fetched = fetchTorrentBytesVerified(context, torrentUrl) ?: return@withContext null
        val (bytes, meta) = fetched
        val dir = getStorageTargetDir(context, subFolder)
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { it.write(bytes) }
        VerifiedTorrentFileResult(outFile, meta)
    }

    private fun cacheFileForUrl(context: Context, normalizedUrl: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalizedUrl.toByteArray())
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return File(getRelayCacheDir(context), "cached_$digest.torrent")
    }

    /**
     * Hedged Mirror Racing `.torrent` fetcher:
     * Launches the fastest/active mirror first; if it stalls past 1500ms, races a fallback mirror
     * in parallel and cancels the slower call immediately on the first valid bencoded payload.
     */
    suspend fun fetchTorrentBytesVerified(
        context: Context,
        torrentUrl: String
    ): Pair<ByteArray, ParsedTorrentMetadata>? = withContext(Dispatchers.IO) {
        val primary = resolveAgainstActiveMirror(context, torrentUrl)
        val cachedFile = cacheFileForUrl(context, primary)
        if (cachedFile.exists() && cachedFile.length() > 16) {
            runCatching {
                val cachedBytes = cachedFile.readBytes()
                if (TorrentMetadataParser.isValidTorrentBytes(cachedBytes)) {
                    val meta = TorrentMetadataParser.parse(cachedBytes)
                    return@withContext cachedBytes to meta
                }
            }
        }

        val candidates = buildMirrorCandidateUrls(context, torrentUrl)
        if (candidates.isEmpty()) return@withContext null
        val activeMirror = getActiveMirror(context)
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        suspend fun fetchSingle(candidate: String): Pair<String, Pair<ByteArray, ParsedTorrentMetadata>>? {
            return try {
                val candidateHttp = candidate.toHttpUrlOrNull()
                val candidateOrigin = candidateHttp?.let { "${it.scheme}://${it.host}" } ?: activeMirror
                val candidateReferer = "${candidateOrigin.trimEnd('/')}/"
                val request = Request.Builder()
                    .url(candidate)
                    .header("User-Agent", ua)
                    .header("Accept", "application/x-bittorrent, application/octet-stream, */*")
                    .header("Referer", candidateReferer)
                    .build()
                val call = okHttpClient.newCall(request)
                suspendCancellableCoroutine { cont ->
                    cont.invokeOnCancellation { runCatching { call.cancel() } }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resume(null)
                        }

                        override fun onResponse(call: Call, response: Response) {
                            val result = try {
                                response.use { res ->
                                    if (!res.isSuccessful) null
                                    else {
                                        val bytes = res.body?.bytes()
                                        if (bytes != null && TorrentMetadataParser.isValidTorrentBytes(bytes)) {
                                            val meta = TorrentMetadataParser.parse(bytes)
                                            candidateOrigin to (bytes to meta)
                                        } else null
                                    }
                                }
                            } catch (_: Exception) {
                                null
                            }
                            if (cont.isActive) cont.resume(result)
                        }
                    })
                }
            } catch (_: CancellationException) {
                throw CancellationException()
            } catch (_: Exception) {
                null
            }
        }

        // Race top 2 mirrors with a 1500ms hedge delay, then sequential tail fallback
        val firstWinner = coroutineScope {
            val resultChannel = Channel<Pair<String, Pair<ByteArray, ParsedTorrentMetadata>>?>(Channel.UNLIMITED)
            val job1 = async(Dispatchers.IO) {
                val res = fetchSingle(candidates[0])
                resultChannel.trySend(res)
                res
            }

            val winner: Pair<String, Pair<ByteArray, ParsedTorrentMetadata>>? = if (candidates.size > 1) {
                val hedged = select<Pair<String, Pair<ByteArray, ParsedTorrentMetadata>>?> {
                    job1.onAwait { it }
                    onTimeout(1500L) { null }
                }
                if (hedged != null) {
                    hedged
                } else {
                    val job2 = async(Dispatchers.IO) {
                        val res = fetchSingle(candidates[1])
                        resultChannel.trySend(res)
                        res
                    }
                    var found: Pair<String, Pair<ByteArray, ParsedTorrentMetadata>>? = null
                    repeat(2) {
                        if (found == null) {
                            found = resultChannel.receive()
                        }
                    }
                    if (found != null) {
                        job1.cancel()
                        job2.cancel()
                    }
                    found
                }
            } else {
                job1.await()
            }
            winner
        }

        if (firstWinner != null) {
            fastestHealthyOrigin = firstWinner.first
            runCatching { FileOutputStream(cachedFile).use { it.write(firstWinner.second.first) } }
            return@withContext firstWinner.second
        }

        // Fallback across any remaining mirrors
        for (candidate in candidates.drop(2)) {
            val res = fetchSingle(candidate)
            if (res != null) {
                fastestHealthyOrigin = res.first
                runCatching { FileOutputStream(cachedFile).use { it.write(res.second.first) } }
                return@withContext res.second
            }
        }
        null
    }

    private fun resolveAgainstActiveMirror(context: Context, rawUrlOrId: String): String {
        val trimmed = rawUrlOrId.trim()
        val activeMirror = getActiveMirror(context).trimEnd('/')
        return when {
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("/") -> "$activeMirror$trimmed"
            trimmed.all { it.isDigit() } && trimmed.isNotEmpty() -> "$activeMirror/download/$trimmed.torrent"
            else -> "$activeMirror/$trimmed"
        }
    }

    private fun buildMirrorCandidateUrls(context: Context, rawUrl: String): List<String> {
        val primary = resolveAgainstActiveMirror(context, rawUrl)
        val path = when {
            primary.contains("/download/") -> "/download/" + primary.substringAfter("/download/")
            else -> null
        }
        val results = linkedSetOf<String>()
        val healthyOrigin = fastestHealthyOrigin?.trimEnd('/')
        if (path != null && !healthyOrigin.isNullOrBlank()) {
            results.add(healthyOrigin + path)
        }
        results.add(primary)
        if (path != null) {
            FALLBACK_MIRRORS.forEach { mirror ->
                results.add(mirror.trimEnd('/') + path)
            }
        }
        return results.toList()
    }

    private fun getActiveMirror(context: Context): String {
        return runCatching {
            AppBrokerPreferences.getInstance(context).current.nyaaMirrorUrl
        }.getOrDefault("https://nyaa.si/")
    }

    fun openTorrentFileInExternalApp(
        context: Context,
        file: File,
        targetPackage: String? = null
    ): Boolean {
        return try {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            // Try ACTION_VIEW first, then ACTION_SEND fallback for clients that only register SEND
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/x-bittorrent")
                clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
                if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            grantReadPermissionForUris(context, viewIntent, listOf(contentUri), targetPackage)
            if (!targetPackage.isNullOrBlank()) {
                if (launchIntentSafely(context, viewIntent)) return true
                val sendFallback = Intent(Intent.ACTION_SEND).apply {
                    type = "application/x-bittorrent"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
                    setPackage(targetPackage)
                    flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                }
                grantReadPermissionForUris(context, sendFallback, listOf(contentUri), targetPackage)
                return launchIntentSafely(context, sendFallback)
            } else {
                val chooser = excludeSelfFromChooser(
                    context,
                    Intent.createChooser(viewIntent, "Open .torrent in Client").apply {
                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                )
                launchIntentSafely(context, chooser)
            }
        } catch (e: Exception) {
            postToast(context, "Saved at ${file.name}. (${e.message})")
            false
        }
    }

    @JvmName("exportBatchMagnetUrlsToTextFile")
    fun exportBatchMagnetsToTextFile(
        context: Context,
        title: String,
        magnets: List<String>
    ): File? {
        val pairs = magnets.mapIndexed { index, m -> "Episode ${index + 1}" to m }
        return exportBatchMagnetsToTextFile(context, title, pairs)
    }

    fun exportBatchMagnetsToTextFile(
        context: Context,
        batchTitle: String,
        items: List<Pair<String, String>>
    ): File? {
        return try {
            val safeTitle = sanitizeFileName(batchTitle, "batch")
            val fileName = "${safeTitle}_links.txt"

            // Clean 1-URI-per-line format so 1DM / IDM / ADM / FDM / Aria2 (`-i`) parse reliably
            val fileContent = items.mapNotNull { (epTitle, rawLink) ->
                val clean = rawLink.trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (clean.startsWith("magnet:?", ignoreCase = true)) {
                    MagnetBuilder.enrichMagnet(clean, epTitle)
                } else clean
            }.joinToString("\n")

            val dir = getStorageTargetDir(context, "Batch_Exports")
            val file = File(dir, fileName)
            file.writeText(fileContent)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeToMediaStoreDownloadsSafely(
                    context = context,
                    fileName = fileName,
                    mimeType = "text/plain",
                    subFolder = "Batch_Exports"
                ) { out ->
                    out.write(fileContent.toByteArray())
                }
            }

            postToast(context, "Saved $fileName (${items.size} links)")
            shareFile(context, file, "text/plain", "Export Batch Links to Downloader")
            file
        } catch (e: Exception) {
            postToast(context, "Failed to save batch file: ${e.message}")
            null
        }
    }

    fun dispatchBatchTextToDownloader(
        context: Context,
        items: List<Pair<String, String>>,
        targetPackage: String?,
        batchTitle: String
    ): Boolean {
        val dispatchItems = items.map { (title, link) ->
            val clean = link.trim()
            if (clean.startsWith("magnet:?", ignoreCase = true)) {
                RelayDispatchItem(title = title, magnetUrl = clean)
            } else {
                RelayDispatchItem(title = title, torrentUrl = clean)
            }
        }
        return dispatchBatchTextFileToClient(context, dispatchItems, targetPackage, batchTitle)
    }

    fun dispatchBatchToClient(
        context: Context,
        items: List<Pair<String, String>>,
        targetPackage: String? = null,
        batchTitle: String
    ): Boolean {
        if (items.isEmpty()) {
            postToast(context, "No items selected")
            return false
        }
        return dispatchBatchTextToDownloader(context, items, targetPackage, batchTitle)
    }

    @Deprecated("Background delay loops are blocked by Android 10-16 BAL; use Auto-Next on Return inside TorrentClientDispatchModal.")
    suspend fun dispatchBatchSequential(
        context: Context,
        items: List<Pair<String, String>>,
        targetPackage: String? = null,
        @Suppress("UNUSED_PARAMETER") delayMs: Long = 700L,
        onItemRelayed: (index: Int, total: Int, title: String, launched: Boolean) -> Unit = { _, _, _, _ -> }
    ): Int {
        val first = items.firstOrNull() ?: return 0
        val ok = withContext(Dispatchers.Main) {
            openMagnetInApp(context, first.second, targetPackage, first.first)
        }
        withContext(Dispatchers.Main) {
            onItemRelayed(1, items.size, first.first, ok)
        }
        return if (ok) 1 else 0
    }

    fun openBatchInExternalTorrentClient(
        context: Context,
        items: List<Pair<String, String>>,
        batchTitle: String
    ) {
        val installed = getInstalledTorrentClients(context)
        val defaultClient = installed.firstOrNull()?.packageName
        dispatchBatchToClient(context, items, defaultClient, batchTitle)
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String = "*/*",
        chooserTitle: String = "Share file via…"
    ) {
        try {
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            grantReadPermissionForUris(context, intent, listOf(contentUri), null)
            val chooser = excludeSelfFromChooser(
                context,
                Intent.createChooser(intent, chooserTitle).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                }
            )
            context.startActivity(chooser)
        } catch (e: Exception) {
            postToast(context, "Unable to share file: ${e.message}")
        }
    }

    fun openWebPage(context: Context, url: String) {
        com.aniflow.core.ui.dispatch.ExternalLinkDispatcher.openExternalUrl(context, url)
    }

    fun shareText(context: Context, title: String, text: String) {
        com.aniflow.core.ui.dispatch.ExternalLinkDispatcher.shareTextSafely(context, title, text)
    }

    private fun sanitizeFileName(raw: String, fallback: String = "release"): String {
        return raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(120)
            .ifBlank { fallback }
    }
}
