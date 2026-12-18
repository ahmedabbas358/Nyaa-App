package com.aniflow.core.ui.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.common.torrent.ParsedTorrentMetadata
import com.aniflow.core.common.torrent.TorrentMetadataParser
import com.aniflow.core.network.HttpClientFactory
import com.aniflow.core.network.resilience.ResilientNyaaDns
import com.aniflow.core.ui.settings.AppBrokerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Metadata for an installed BitTorrent or download manager application.
 */
data class TorrentAppDescriptor(
    val packageName: String,
    val displayName: String,
    val supportsMultiLinkImport: Boolean = false,
    val handlesMagnet: Boolean = true,
    val handlesTorrentFile: Boolean = true,
    val handlesMultiTorrent: Boolean = false
)

/**
 * Result of a verified `.torrent` download + bencode inspection.
 */
data class VerifiedTorrentFileResult(
    val file: File,
    val metadata: ParsedTorrentMetadata
)

/**
 * Multi-Download Broker Bridge for BitTorrent & Download Manager apps:
 * - Cookie-aware & DNS-resilient `.torrent` fetching across Nyaa mirrors
 * - Bencode integrity verification rejecting HTML/DDoS-Guard pages before saving
 * - Multi-URI / Batch `.torrent` (`ACTION_SEND_MULTIPLE`) & paced sequential relay
 *   to 1DM, 1DM+, ADM, FDM, LibreTorrent, Flud, BiglyBT, TorrSE, μTorrent, BitTorrent
 */
object TorrentClientBridge {

    private val KNOWN_TORRENT_CLIENTS = listOf(
        TorrentAppDescriptor("idm.internet.download.manager.plus", "1DM+", supportsMultiLinkImport = true),
        TorrentAppDescriptor("idm.internet.download.manager", "1DM", supportsMultiLinkImport = true),
        TorrentAppDescriptor("idm.internet.download.manager.lite", "1DM Lite", supportsMultiLinkImport = true),
        TorrentAppDescriptor("com.dv.adm", "ADM", supportsMultiLinkImport = true),
        TorrentAppDescriptor("com.dv.adm.pay", "ADM Pro", supportsMultiLinkImport = true),
        TorrentAppDescriptor("org.freedownloadmanager.fdm", "Free Download Manager", supportsMultiLinkImport = true),
        TorrentAppDescriptor("org.fdm.android", "FDM Android", supportsMultiLinkImport = true),
        TorrentAppDescriptor("org.proninyaroslav.libretorrent", "LibreTorrent", supportsMultiLinkImport = true),
        TorrentAppDescriptor("com.delphicoder.flud", "Flud", supportsMultiLinkImport = true),
        TorrentAppDescriptor("com.delphicoder.flud.paid", "Flud Pro", supportsMultiLinkImport = true),
        TorrentAppDescriptor("com.biglybt.android.client", "BiglyBT", supportsMultiLinkImport = true),
        TorrentAppDescriptor("intelligems.torrdroid", "TorrDroid", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.frostwire.android", "FrostWire", supportsMultiLinkImport = false),
        TorrentAppDescriptor("com.pikcloud.pikpak", "PikPak", supportsMultiLinkImport = true),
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

    private val okHttpClient by lazy {
        HttpClientFactory.createOkHttpClient(
            connectTimeoutSec = 15,
            readTimeoutSec = 25,
            enableLogging = false
        ).newBuilder()
            .dns(ResilientNyaaDns())
            .build()
    }

    private fun postToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, duration).show()
        }
    }

    private fun Context.findActivity(): Activity? {
        var cur: Context? = this
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return null
    }

    private fun launchIntentSafely(context: Context, intent: Intent): Boolean {
        val activity = context.findActivity()
        if (activity != null) {
            return try {
                val fgIntent = Intent(intent).apply {
                    flags = flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv()
                }
                activity.startActivity(fgIntent)
                true
            } catch (_: Exception) {
                try {
                    val newTaskIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    activity.startActivity(newTaskIntent)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }
        return try {
            val newTaskIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(newTaskIntent)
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
        val probeMulti = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/x-bittorrent").setPackage(packageName)
        return queryActivitiesCompat(context.packageManager, probeMulti).isNotEmpty()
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
                discovered[client.packageName] = client.copy(
                    handlesMagnet = magnetOk,
                    handlesTorrentFile = torrentOk,
                    handlesMultiTorrent = multiTorrentOk
                )
            } catch (_: Exception) {}
        }

        val probeIntents = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("magnet:?xt=urn:btih:0000000000000000000000000000000000000000")),
            Intent(Intent.ACTION_VIEW).setType("application/x-bittorrent"),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/x-bittorrent")
        )
        for (probe in probeIntents) {
            for (info in queryActivitiesCompat(pm, probe)) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (!discovered.containsKey(pkg) && pkg != context.packageName) {
                    val label = info.loadLabel(pm).toString().ifBlank { pkg }
                    val multiText = pkg.contains("idm") || pkg.contains("adm") || pkg.contains("fdm") ||
                        pkg.contains("flud") || pkg.contains("libretorrent") || pkg.contains("biglybt")
                    discovered[pkg] = TorrentAppDescriptor(
                        packageName = pkg,
                        displayName = label,
                        supportsMultiLinkImport = multiText,
                        handlesMagnet = canPackageHandleMagnet(context, pkg),
                        handlesTorrentFile = canPackageHandleTorrentFile(context, pkg),
                        handlesMultiTorrent = canPackageHandleMultipleTorrents(context, pkg)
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
        label: String = "NyaaFlow Magnet Link",
        toastMessage: String = "Copied to clipboard"
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard?.setPrimaryClip(clip)
        if (toastMessage.isNotBlank()) {
            postToast(context, toastMessage)
        }
    }

    fun copyBatchMagnets(
        context: Context,
        magnets: List<String>
    ) {
        val cleanLinks = magnets.map { it.trim() }
            .filter { it.isNotBlank() }
            .map { if (it.startsWith("magnet:?", ignoreCase = true)) MagnetBuilder.enrichMagnet(it) else it }
        if (cleanLinks.isEmpty()) {
            postToast(context, "No links to copy")
            return
        }
        val joined = cleanLinks.joinToString("\n")
        copyToClipboard(
            context = context,
            text = joined,
            label = "NyaaFlow Batch Links (${cleanLinks.size})",
            toastMessage = "Copied ${cleanLinks.size} enriched links to clipboard"
        )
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
        val targetPackages = if (!targetPackage.isNullOrBlank()) {
            listOf(targetPackage)
        } else {
            val resolved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.queryIntentActivities(intent, 0)
                }
            } catch (_: Exception) {
                emptyList()
            }
            resolved.mapNotNull { it.activityInfo?.packageName }
                .filter { it != context.packageName }
                .distinct()
        }
        for (pkg in targetPackages) {
            for (uri in uris) {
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
            if (!canPackageHandleMagnet(context, targetPackage)) {
                return false
            }
            val explicitIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(targetPackage)
            }
            if (launchIntentSafely(context, explicitIntent)) {
                return true
            }
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, uri)
        val chooser = excludeSelfFromChooser(
            context,
            Intent.createChooser(viewIntent, title ?: "Open in Download / Torrent Client")
        )
        if (launchIntentSafely(context, chooser)) {
            return true
        }
        copyToClipboard(
            context = context,
            text = resolvedUri,
            toastMessage = "No torrent client found. Link copied to clipboard."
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
            ?: return false to "Could not download or verify .torrent (mirror blocked or unavailable)."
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

        CoroutineScope(Dispatchers.IO).launch {
            var success = 0
            val total = items.size
            val safeSubFolder = folder.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            postToast(context, "Downloading & verifying $total .torrent files…")

            items.forEachIndexed { idx, (title, url) ->
                val safeTitle = sanitizeFileName(title, "ep_${idx + 1}")
                val verified = fetchAndVerifyTorrent(context, url, "$safeTitle.torrent", safeSubFolder)
                if (verified != null) {
                    success++
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        writeToMediaStoreDownloadsSafely(
                            context = context,
                            fileName = verified.file.name,
                            mimeType = "application/x-bittorrent",
                            subFolder = safeSubFolder
                        ) { out -> verified.file.inputStream().use { it.copyTo(out) } }
                    }
                }
                mainHandler.post { onProgress(idx + 1, total) }
            }

            postToast(context, "Saved $success/$total verified .torrent files", Toast.LENGTH_LONG)
            mainHandler.post { onFinished(success) }
        }
    }

    /**
     * Downloads, validates, and dispatches ALL selected `.torrent` files in a single OS share/send intent
     * (`ACTION_SEND_MULTIPLE` with `application/x-bittorrent`) or sequential client fallback.
     */
    suspend fun dispatchBatchViaTorrentFiles(
        context: Context,
        items: List<Pair<String, String>>, // title to (torrentUrl or magnetUri)
        targetPackage: String? = null,
        onProgress: (completed: Int, total: Int, currentTitle: String) -> Unit = { _, _, _ -> }
    ): Pair<Int, Int> {
        if (items.isEmpty()) return 0 to 0
        val uris = ArrayList<Uri>()
        val fallbackMagnets = mutableListOf<Pair<String, String>>()
        val cacheDir = getRelayCacheDir(context)
        val semaphore = Semaphore(3)

        val fetched = coroutineScope {
            items.mapIndexed { idx, (title, link) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        mainHandler.post { onProgress(idx, items.size, title) }
                        val trimmed = link.trim()
                        val resolvedTorrentUrl = when {
                            trimmed.startsWith("http", ignoreCase = true) -> trimmed
                            trimmed.all { it.isDigit() } && trimmed.isNotEmpty() -> resolveAgainstActiveMirror(context, "/download/$trimmed.torrent")
                            trimmed.startsWith("/") -> resolveAgainstActiveMirror(context, trimmed)
                            else -> null
                        }
                        if (resolvedTorrentUrl != null) {
                            val fileName = "${sanitizeFileName(title, "ep_${idx + 1}")}.torrent"
                            val verified = fetchTorrentBytesVerified(context, resolvedTorrentUrl)
                            if (verified != null) {
                                val outFile = File(cacheDir, fileName)
                                FileOutputStream(outFile).use { it.write(verified.first) }
                                val contentUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    outFile
                                )
                                return@async contentUri to null
                            }
                        }
                        null to (title to trimmed)
                    }
                }
            }.awaitAll()
        }

        fetched.forEach { (uri, fallback) ->
            if (uri != null) uris.add(uri)
            if (fallback != null) fallbackMagnets.add(fallback)
        }
        mainHandler.post { onProgress(items.size, items.size, "Done") }

        var launchedMultiTorrent = false
        if (uris.isNotEmpty()) {
            withContext(Dispatchers.Main) {
                launchedMultiTorrent = try {
                    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "application/x-bittorrent"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        val clip = ClipData.newUri(context.contentResolver, "Torrents", uris.first())
                        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                        clipData = clip
                        if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                    grantReadPermissionForUris(context, intent, uris, targetPackage)
                    if (!targetPackage.isNullOrBlank()) {
                        launchIntentSafely(context, intent)
                    } else {
                        val chooser = excludeSelfFromChooser(
                            context,
                            Intent.createChooser(intent, "Send ${uris.size} Torrents").apply {
                                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                            }
                        )
                        launchIntentSafely(context, chooser)
                    }
                } catch (_: Exception) {
                    false
                }
            }
        }

        if (!launchedMultiTorrent && uris.isNotEmpty()) {
            // Fallback: send one-by-one if target package rejects ACTION_SEND_MULTIPLE
            dispatchUriBatchSequential(context, uris, targetPackage)
        }
        if (fallbackMagnets.isNotEmpty()) {
            dispatchBatchToClient(context, fallbackMagnets, targetPackage, "Magnet Fallback (${fallbackMagnets.size})")
        }
        return (uris.size + fallbackMagnets.size) to items.size
    }

    private suspend fun dispatchUriBatchSequential(
        context: Context,
        uris: List<Uri>,
        targetPackage: String?
    ) {
        for (uri in uris) {
            withContext(Dispatchers.Main) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/x-bittorrent")
                        if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                    context.startActivity(intent)
                }
            }
            delay(650L)
        }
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

    suspend fun fetchTorrentBytesVerified(
        context: Context,
        torrentUrl: String
    ): Pair<ByteArray, ParsedTorrentMetadata>? = withContext(Dispatchers.IO) {
        val candidates = buildMirrorCandidateUrls(context, torrentUrl)
        val activeMirror = getActiveMirror(context)
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

        for (candidate in candidates) {
            try {
                val candidateReferer = candidate.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}/" } ?: activeMirror
                val request = Request.Builder()
                    .url(candidate)
                    .header("User-Agent", ua)
                    .header("Accept", "application/x-bittorrent, application/octet-stream, */*")
                    .header("Referer", candidateReferer)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val bytes = response.body?.bytes() ?: return@use
                    if (TorrentMetadataParser.isValidTorrentBytes(bytes)) {
                        val meta = TorrentMetadataParser.parse(bytes)
                        return@withContext bytes to meta
                    }
                }
            } catch (_: Exception) {}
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
        val results = linkedSetOf(primary)
        val path = when {
            primary.contains("/download/") -> "/download/" + primary.substringAfter("/download/")
            else -> null
        }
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
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/x-bittorrent")
                clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
                if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            grantReadPermissionForUris(context, intent, listOf(contentUri), targetPackage)
            if (!targetPackage.isNullOrBlank()) {
                launchIntentSafely(context, intent)
            } else {
                val chooser = excludeSelfFromChooser(
                    context,
                    Intent.createChooser(intent, "Open .torrent in Client").apply {
                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                )
                launchIntentSafely(context, chooser)
            }
        } catch (e: Exception) {
            postToast(context, "Saved at ${file.name}. Open from your torrent client. (${e.message})")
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

            val textBuilder = StringBuilder()
            textBuilder.appendLine("# NyaaFlow Multi-Relay Links: $batchTitle")
            textBuilder.appendLine("# Compatible with 1DM, IDM, ADM, FDM, JDownloader, Aria2 (`aria2c -i`)")
            textBuilder.appendLine()
            for ((epTitle, rawLink) in items) {
                val enriched = if (rawLink.startsWith("magnet:?", ignoreCase = true)) {
                    MagnetBuilder.enrichMagnet(rawLink, epTitle)
                } else rawLink
                textBuilder.appendLine("# $epTitle")
                textBuilder.appendLine(enriched)
                textBuilder.appendLine()
            }
            val fileContent = textBuilder.toString()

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
        if (items.isEmpty()) return false
        val enrichedLinks = items.map { (title, rawLink) ->
            val trimmed = rawLink.trim()
            if (trimmed.startsWith("magnet:?", ignoreCase = true)) {
                MagnetBuilder.enrichMagnet(trimmed, title)
            } else {
                resolveAgainstActiveMirror(context, trimmed)
            }
        }.filter { it.isNotBlank() }
        if (enrichedLinks.isEmpty()) return false
        copyBatchMagnets(context, enrichedLinks)

        val payload = enrichedLinks.joinToString("\n")
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, batchTitle)
            putExtra(Intent.EXTRA_TEXT, payload)
            if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
        }
        val launched = if (!targetPackage.isNullOrBlank()) {
            launchIntentSafely(context, sendIntent)
        } else {
            val chooser = excludeSelfFromChooser(
                context,
                Intent.createChooser(sendIntent, "Send ${enrichedLinks.size} Links")
            )
            launchIntentSafely(context, chooser)
        }
        if (!launched) {
            postToast(context, "Copied ${enrichedLinks.size} links — paste inside your client", Toast.LENGTH_LONG)
        }
        return launched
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

        val resolvedLinks = items.map { (title, link) ->
            val clean = link.trim()
            val finalUri = if (clean.startsWith("magnet:?", ignoreCase = true)) {
                MagnetBuilder.enrichMagnet(clean, title)
            } else {
                resolveAgainstActiveMirror(context, clean)
            }
            title to finalUri
        }

        val rawUris = resolvedLinks.map { it.second }.filter { it.isNotBlank() }
        copyBatchMagnets(context, rawUris)

        val pkg = targetPackage ?: getInstalledTorrentClients(context).firstOrNull()?.packageName
        if (pkg != null && (pkg.contains("idm") || pkg.contains("adm") || pkg.contains("fdm"))) {
            try {
                val multiIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_SUBJECT, batchTitle)
                    putExtra(Intent.EXTRA_TEXT, rawUris.joinToString("\n"))
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(multiIntent)
                postToast(context, "Sent ${rawUris.size} links to downloader", Toast.LENGTH_LONG)
                return true
            } catch (_: Exception) {}
        }

        // Launch sequential dispatch on background coroutine cleanly
        CoroutineScope(Dispatchers.IO).launch {
            dispatchBatchSequential(context, resolvedLinks, targetPackage = pkg)
        }
        return true
    }

    suspend fun dispatchBatchSequential(
        context: Context,
        items: List<Pair<String, String>>,
        targetPackage: String? = null,
        delayMs: Long = 700L,
        onItemRelayed: (index: Int, total: Int, title: String, launched: Boolean) -> Unit = { _, _, _, _ -> }
    ): Int {
        var success = 0
        for ((index, pair) in items.withIndex()) {
            val (title, uri) = pair
            val ok = withContext(Dispatchers.Main) {
                openMagnetInApp(context, uri, targetPackage, title)
            }
            if (ok) success++
            withContext(Dispatchers.Main) {
                onItemRelayed(index + 1, items.size, title, ok)
            }
            if (index < items.lastIndex) {
                delay(delayMs)
            }
        }
        return success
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
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
        try {
            val resolved = resolveAgainstActiveMirror(context, url)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(resolved)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            postToast(context, "Cannot open browser: ${e.message}")
        }
    }

    fun shareText(context: Context, title: String, text: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val chooser = Intent.createChooser(intent, "Share via…").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            postToast(context, "Unable to share text")
        }
    }

    private fun sanitizeFileName(raw: String, fallback: String = "release"): String {
        return raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(120)
            .ifBlank { fallback }
    }
}
