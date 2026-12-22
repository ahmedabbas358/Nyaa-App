package com.aniflow.core.common.torrent

import com.aniflow.core.common.sanitization.PathSanitizer
import java.io.File
import java.net.URI
import java.util.Locale

data class StorageSafetyCheckResult(
    val isAllowed: Boolean,
    val reasons: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

/**
 * Pure-Kotlin safety & legal hygiene guard for torrent downloads, paths, and remote servers.
 * Prevents path traversal, insufficient disk space failures, executable auto-handling,
 * and accidental plaintext credential exposure over public HTTP.
 */
object StorageSafetyGuard {

    val DANGEROUS_EXTENSIONS = setOf(
        "exe", "msi", "bat", "cmd", "sh", "ps1", "vbs", "js", "jar", "apk", "scr", "com", "pif", "dll", "so"
    )

    val PARTIAL_EXTENSIONS = setOf("part", "!qb", "aria2", "tmp", "crdownload", "partial")

    fun checkFreeSpace(
        requiredBytes: Long,
        availableBytes: Long,
        safetyMarginBytes: Long = 250L * 1024L * 1024L
    ): StorageSafetyCheckResult {
        if (requiredBytes <= 0L) {
            return StorageSafetyCheckResult(isAllowed = true)
        }
        val needed = requiredBytes + safetyMarginBytes.coerceAtLeast(0L)
        return if (availableBytes >= needed) {
            StorageSafetyCheckResult(isAllowed = true)
        } else {
            StorageSafetyCheckResult(
                isAllowed = false,
                reasons = listOf("Insufficient free storage space (need ${needed / (1024 * 1024)} MB, have ${availableBytes / (1024 * 1024)} MB)")
            )
        }
    }

    fun isDangerousFile(fileNameOrPath: String): Boolean {
        val ext = fileNameOrPath.substringAfterLast('/', fileNameOrPath)
            .substringAfterLast('\\')
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
        return ext in DANGEROUS_EXTENSIONS
    }

    fun isPartialFile(fileNameOrPath: String): Boolean {
        val lower = fileNameOrPath.lowercase(Locale.ROOT)
        return PARTIAL_EXTENSIONS.any { lower.endsWith(".$it") }
    }

    fun validateTorrentFilePaths(rootDir: File, relativePaths: List<String>): StorageSafetyCheckResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        for (raw in relativePaths) {
            if (isDangerousFile(raw)) {
                warnings.add("Blocked executable/script file from auto-handling: ${raw.substringAfterLast('/')}")
            }
            try {
                PathSanitizer.ensureInsideStorageRoot(rootDir, raw)
            } catch (e: SecurityException) {
                errors.add(e.message ?: "Unsafe path rejected: $raw")
            }
        }
        return StorageSafetyCheckResult(
            isAllowed = errors.isEmpty(),
            reasons = errors,
            warnings = warnings
        )
    }

    fun validateRemoteServerUrl(rawUrl: String): StorageSafetyCheckResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return StorageSafetyCheckResult(isAllowed = true)
        val uri = runCatching { URI(if ("://" in trimmed) trimmed else "http://$trimmed") }.getOrNull()
            ?: return StorageSafetyCheckResult(false, reasons = listOf("Malformed server URL"))
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return StorageSafetyCheckResult(false, reasons = listOf("Only http:// or https:// endpoints are allowed"))
        }
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val isLocalOrLan = host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.matches(Regex("""172\.(1[6-9]|2\d|3[01])\..*""")) ||
            host.endsWith(".local") ||
            host.endsWith(".lan")

        val warnings = if (scheme == "http" && !isLocalOrLan) {
            listOf("Warning: Unencrypted HTTP over a non-LAN host exposes credentials. Use HTTPS or VPN.")
        } else {
            emptyList()
        }
        return StorageSafetyCheckResult(isAllowed = true, warnings = warnings)
    }
}
