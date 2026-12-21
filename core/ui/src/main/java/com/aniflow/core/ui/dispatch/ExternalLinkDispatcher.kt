package com.aniflow.core.ui.dispatch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.common.transfer.LinkKind
import com.aniflow.core.common.transfer.TransferLinkValidator
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.util.RelayDispatchItem
import com.aniflow.core.ui.util.TorrentClientBridge

/**
 * Typed outcome returned by [ExternalLinkDispatcher] for every single or batch dispatch attempt.
 */
sealed class DispatchOutcome {
    data class SentDirect(val targetName: String, val count: Int, val channel: String) : DispatchOutcome()
    data class OpenedChooser(val count: Int, val channel: String) : DispatchOutcome()
    data class OpenedBrowser(val url: String) : DispatchOutcome()
    data class CopiedFallback(val count: Int, val instruction: String) : DispatchOutcome()
    data class ValidationFailed(val reason: String) : DispatchOutcome()
}

/**
 * Centralized External Link Dispatcher implementing strict validation, sanitization,
 * URI normalization, deduplication, and a guaranteed 3-tier fallback chain:
 * 1. Direct target app / platform Intent (excluding self to avoid loops)
 * 2. External browser (for HTTP/HTTPS targets)
 * 3. Automatic clipboard copy + clear user guidance toast
 */
object ExternalLinkDispatcher {

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun postToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, duration).show()
        }
    }

    private fun getActiveMirror(context: Context): String {
        return runCatching {
            AppBrokerPreferences.getInstance(context).current.nyaaMirrorUrl
        }.getOrDefault("https://nyaa.si/")
    }

    private fun recordActivity(
        context: Context,
        category: ActivityCategory,
        title: String,
        subtitle: String
    ) {
        runCatching {
            AppActivityLogStore.getInstance(context).record(
                category = category,
                title = title,
                subtitle = subtitle
            )
        }
    }

    /**
     * Opens any validated external URL (HTTP/HTTPS or magnet) safely with automatic fallback.
     */
    fun openExternalUrl(
        context: Context,
        rawUrl: String,
        title: String? = null
    ): DispatchOutcome {
        val activeMirror = getActiveMirror(context)
        val validated = TransferLinkValidator.validateAndNormalize(rawUrl, activeMirror)
        if (!validated.isValid) {
            val reason = validated.errorReason ?: "Invalid or unsupported URL"
            postToast(context, reason)
            return DispatchOutcome.ValidationFailed(reason)
        }

        if (validated.kind == LinkKind.MAGNET) {
            return dispatchMagnetOrTorrent(
                context = context,
                rawUri = validated.normalized,
                title = title ?: "Magnet Link",
                targetPackage = null
            )
        }

        // Tier 1 / 2: External browser Intent
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(validated.normalized)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val opened = try {
            context.startActivity(browserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }

        if (opened) {
            recordActivity(
                context = context,
                category = ActivityCategory.PORTAL,
                title = title?.ifBlank { null } ?: "Opened external link",
                subtitle = validated.normalized
            )
            return DispatchOutcome.OpenedBrowser(validated.normalized)
        }

        // Tier 3: Clipboard fallback with clear instruction
        val instruction = "No browser found — link copied to clipboard. Paste into your browser."
        TorrentClientBridge.copyToClipboard(
            context = context,
            text = validated.normalized,
            label = title ?: "NyaaFlow Link",
            toastMessage = instruction
        )
        return DispatchOutcome.CopiedFallback(count = 1, instruction = instruction)
    }

    /**
     * Dispatches a single magnet or `.torrent` link with full validation & 3-tier fallback.
     */
    fun dispatchMagnetOrTorrent(
        context: Context,
        rawUri: String,
        title: String,
        targetPackage: String? = null
    ): DispatchOutcome {
        val activeMirror = getActiveMirror(context)
        val validated = TransferLinkValidator.validateAndNormalize(rawUri, activeMirror)
        if (!validated.isValid) {
            val reason = validated.errorReason ?: "Invalid link"
            postToast(context, reason)
            return DispatchOutcome.ValidationFailed(reason)
        }

        val effectiveUri = if (validated.kind == LinkKind.MAGNET) {
            MagnetBuilder.enrichMagnet(validated.normalized, title)
        } else {
            validated.normalized
        }

        // Tier 1: Direct app or system chooser
        val launched = if (validated.kind == LinkKind.MAGNET) {
            TorrentClientBridge.openMagnetInApp(context, effectiveUri, targetPackage, title)
        } else {
            TorrentClientBridge.openInExternalTorrentClient(
                context = context,
                magnetUri = null,
                torrentUrl = effectiveUri,
                title = title,
                targetPackage = targetPackage
            )
        }

        if (launched) {
            recordActivity(
                context = context,
                category = ActivityCategory.RELAY,
                title = title,
                subtitle = if (!targetPackage.isNullOrBlank()) "Sent to $targetPackage" else "Sent via external app"
            )
            return if (!targetPackage.isNullOrBlank()) {
                DispatchOutcome.SentDirect(targetPackage, 1, validated.kind.name)
            } else {
                DispatchOutcome.OpenedChooser(1, validated.kind.name)
            }
        }

        // Tier 2: External browser for HTTP(S) torrent URLs
        if (validated.kind == LinkKind.TORRENT_HTTP || validated.kind == LinkKind.WEB_HTTP) {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUri)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val browserOk = runCatching { context.startActivity(browserIntent); true }.getOrDefault(false)
            if (browserOk) {
                return DispatchOutcome.OpenedBrowser(effectiveUri)
            }
        }

        // Tier 3: Clipboard fallback
        val instruction = "Copied link — open your downloader or torrent client and paste it."
        TorrentClientBridge.copyToClipboard(
            context = context,
            text = effectiveUri,
            label = title,
            toastMessage = instruction
        )
        return DispatchOutcome.CopiedFallback(count = 1, instruction = instruction)
    }

    /**
     * Validates, deduplicates, and dispatches a batch of links to an external downloader or chooser.
     */
    fun dispatchBatchLinks(
        context: Context,
        items: List<RelayDispatchItem>,
        targetPackage: String?,
        batchTitle: String,
        compactMode: Boolean = false
    ): DispatchOutcome {
        if (items.isEmpty()) {
            return DispatchOutcome.ValidationFailed("Batch is empty")
        }
        val activeMirror = getActiveMirror(context)
        val rawPairs = items.map { item ->
            val preferred = item.magnetUrl?.takeIf { it.isNotBlank() }
                ?: item.torrentUrl?.takeIf { it.isNotBlank() }
                ?: item.preferredUri
            item.title to preferred
        }
        val report = TransferLinkValidator.deduplicateBatch(rawPairs, activeMirror)
        if (report.accepted.isEmpty()) {
            val reason = report.invalidReasons.firstOrNull() ?: "No valid links in batch"
            postToast(context, reason)
            return DispatchOutcome.ValidationFailed(reason)
        }

        val cleanItems = report.accepted.map { (title, validated) ->
            if (validated.kind == LinkKind.MAGNET) {
                RelayDispatchItem(
                    title = title,
                    magnetUrl = validated.normalized
                )
            } else {
                RelayDispatchItem(
                    title = title,
                    torrentUrl = validated.normalized
                )
            }
        }

        val useCompact = compactMode || cleanItems.size > com.aniflow.core.common.transfer.BatchDispatchPlanner.AUTO_COMPACT_THRESHOLD_ITEMS
        val dedupNote = buildString {
            append("${cleanItems.size} link(s)")
            if (report.duplicateCount > 0) append(" • ${report.duplicateCount} dup removed")
            if (report.invalidCount > 0) append(" • ${report.invalidCount} invalid skipped")
        }

        if (TorrentClientBridge.is1dmPackage(targetPackage) && !targetPackage.isNullOrBlank()) {
            val res = TorrentClientBridge.dispatchBatchTo1dm(
                context = context,
                items = cleanItems,
                targetPackage = targetPackage,
                batchTitle = batchTitle,
                compactMode = useCompact
            )
            if (res.launched) {
                recordActivity(
                    context = context,
                    category = ActivityCategory.RELAY,
                    title = batchTitle,
                    subtitle = "1DM (${res.channel.name}): $dedupNote"
                )
                return DispatchOutcome.SentDirect(targetPackage, res.itemCount, res.channel.name)
            }
            return DispatchOutcome.CopiedFallback(res.itemCount, res.message)
        }

        val launched = TorrentClientBridge.sendMultiLinksTextToApp(
            context = context,
            items = cleanItems,
            targetPackage = targetPackage,
            batchTitle = batchTitle,
            compactMode = useCompact
        )

        return if (launched) {
            recordActivity(
                context = context,
                category = ActivityCategory.RELAY,
                title = batchTitle,
                subtitle = "Batch dispatched ($dedupNote)"
            )
            if (!targetPackage.isNullOrBlank()) {
                DispatchOutcome.SentDirect(targetPackage, cleanItems.size, "BATCH_TEXT")
            } else {
                DispatchOutcome.OpenedChooser(cleanItems.size, "BATCH_TEXT")
            }
        } else {
            val instruction = "Saved / copied $dedupNote — open your downloader to import."
            postToast(context, instruction, Toast.LENGTH_LONG)
            DispatchOutcome.CopiedFallback(cleanItems.size, instruction)
        }
    }

    /**
     * Shares text safely through Android share sheet excluding self, with clipboard fallback.
     */
    fun shareTextSafely(
        context: Context,
        title: String,
        text: String
    ): DispatchOutcome {
        val cleanText = TransferLinkValidator.sanitizeRaw(text)
        if (cleanText.isBlank()) {
            return DispatchOutcome.ValidationFailed("Nothing to share")
        }
        return try {
            val selfComponent = ComponentName(context.packageName, "com.aniflow.MainActivity")
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, cleanText)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val chooser = Intent.createChooser(intent, "Share via…").apply {
                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(selfComponent))
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(chooser)
            DispatchOutcome.OpenedChooser(1, "SHARE_TEXT")
        } catch (_: Exception) {
            val instruction = "Share unavailable — copied to clipboard."
            TorrentClientBridge.copyToClipboard(context, cleanText, title, instruction)
            DispatchOutcome.CopiedFallback(1, instruction)
        }
    }
}
