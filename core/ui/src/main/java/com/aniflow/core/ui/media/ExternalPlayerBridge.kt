package com.aniflow.core.ui.media

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

data class ExternalPlayerApp(
    val packageName: String,
    val displayName: String
)

/**
 * Smart External Video Player bridge for MPV-Android, MX Player (Pro/Free), VLC, and Nova Video Player.
 * Preserves title, subtitle URI, and playback position, and parses return position from ActivityResult.
 */
object ExternalPlayerBridge {

    private val KNOWN_PLAYERS = listOf(
        "is.xyz.mpv" to "mpv-android",
        "com.mxtech.videoplayer.pro" to "MX Player Pro",
        "com.mxtech.videoplayer.ad" to "MX Player",
        "org.videolan.vlc" to "VLC",
        "org.courville.nova" to "Nova Video Player"
    )

    fun getInstalledPlayers(context: Context): List<ExternalPlayerApp> {
        val pm = context.packageManager
        return KNOWN_PLAYERS.mapNotNull { (pkg, fallbackName) ->
            val info = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
            }.getOrNull() ?: return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(fallbackName)
            ExternalPlayerApp(packageName = pkg, displayName = label)
        }
    }

    fun buildLaunchIntent(
        packageName: String?,
        videoUri: Uri,
        title: String,
        subtitleUri: Uri? = null,
        positionMs: Long = 0L
    ): Intent {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(videoUri, "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("title", title)
            putExtra("return_result", true)
            if (positionMs > 1_000L) {
                putExtra("position", positionMs.toInt())
                putExtra("from_start", false)
            }
            if (subtitleUri != null) {
                putExtra("subs", arrayOf(subtitleUri))
                putExtra("subs.enable", arrayOf(subtitleUri))
                putExtra("subtitles_location", subtitleUri.toString())
            }
            if (!packageName.isNullOrBlank()) {
                setPackage(packageName)
            }
        }
        return if (packageName.isNullOrBlank()) Intent.createChooser(intent, title) else intent
    }

    /**
     * Extracts `(positionMs, durationMs)` returned by MX Player, VLC, or mpv-android when closing.
     */
    fun parseReturnPositionMs(data: Intent?): Pair<Long?, Long?> {
        if (data == null) return null to null
        val posInt = data.getIntExtra("position", -1)
        val posLong = data.getLongExtra("extra_position", -1L)
        val positionMs = when {
            posInt > 0 -> posInt.toLong()
            posLong > 0L -> posLong
            else -> null
        }
        val durInt = data.getIntExtra("duration", -1)
        val durLong = data.getLongExtra("extra_duration", -1L)
        val durationMs = when {
            durInt > 0 -> durInt.toLong()
            durLong > 0L -> durLong
            else -> null
        }
        return positionMs to durationMs
    }
}
