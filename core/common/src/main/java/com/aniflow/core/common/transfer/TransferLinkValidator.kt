package com.aniflow.core.common.transfer

/**
 * Classification of a validated link or torrent reference.
 */
enum class LinkKind {
    MAGNET,
    TORRENT_HTTP,
    WEB_HTTP,
    INVALID
}

/**
 * Result of validating, sanitizing, and normalizing a single link.
 */
data class ValidatedLink(
    val raw: String,
    val normalized: String,
    val kind: LinkKind,
    val dedupKey: String,
    val errorReason: String? = null
) {
    val isValid: Boolean get() = kind != LinkKind.INVALID
}

/**
 * Report summarizing batch deduplication and validation results.
 */
data class DeduplicationReport<T>(
    val accepted: List<T>,
    val duplicateCount: Int,
    val invalidCount: Int,
    val invalidReasons: List<String>
)

/**
 * Pure-Kotlin exponential backoff and retry policy for transfer workers.
 */
data class ExponentialBackoffPolicy(
    val baseDelayMs: Long = 500L,
    val multiplier: Double = 2.5,
    val maxDelayMs: Long = 6_000L,
    val maxAttempts: Int = 3
) {
    /**
     * Returns retry delay in milliseconds for a 0-indexed retry attempt (0 -> baseDelayMs).
     */
    fun delayForAttempt(attemptIndex: Int): Long {
        if (attemptIndex <= 0) return baseDelayMs.coerceAtMost(maxDelayMs)
        var current = baseDelayMs.toDouble()
        repeat(attemptIndex) {
            current *= multiplier
            if (current >= maxDelayMs) return maxDelayMs
        }
        return current.toLong().coerceIn(0L, maxDelayMs)
    }

    /**
     * Returns whether an HTTP status code is transient and safe to retry with backoff.
     */
    fun isRetryableHttpCode(code: Int): Boolean {
        return code == 408 || code == 429 || code in 500..599
    }
}

/**
 * Pure-Kotlin URL/magnet sanitizer, validator, normalizer, and batch deduplicator.
 * Rejects dangerous schemes, strips control/zero-width characters, resolves relative Nyaa
 * paths or numeric IDs against the active mirror, and deduplicates by btih / download ID.
 */
object TransferLinkValidator {

    private val UNSAFE_SCHEMES = listOf(
        "javascript:",
        "file:",
        "data:",
        "content:",
        "intent:",
        "vbscript:",
        "blob:"
    )

    private val BTIH_REGEX = Regex("""[?&]xt=urn:btih:([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE)
    private val HEX_40_REGEX = Regex("""^[0-9a-fA-F]{40}$""")
    private val BASE32_32_REGEX = Regex("""^[A-Za-z2-7]{32}$""")
    private val NYAA_DOWNLOAD_ID_REGEX = Regex("""/download/(\d+)\.torrent(?:\?.*)?$""", RegexOption.IGNORE_CASE)
    private val HTTP_HOST_REGEX = Regex("""^https?://([A-Za-z0-9.\-]+(?::\d+)?)(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)

    /**
     * Removes ASCII control characters, zero-width unicode characters, and surrounding whitespace.
     */
    fun sanitizeRaw(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val code = ch.code
            val isControl = code in 0x00..0x1F || code == 0x7F
            val isZeroWidth = ch == '\u200B' || ch == '\u200C' || ch == '\u200D' ||
                ch == '\uFEFF' || ch == '\u2066' || ch == '\u2067' || ch == '\u2068' || ch == '\u2069'
            if (!isControl && !isZeroWidth) {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    /**
     * Validates and normalizes a raw magnet URI, HTTP(S) URL, relative `/download/...` path,
     * or numeric Nyaa release ID.
     */
    fun validateAndNormalize(
        raw: String,
        activeMirrorBase: String = "https://nyaa.si"
    ): ValidatedLink {
        val cleaned = sanitizeRaw(raw)
        if (cleaned.isBlank()) {
            return ValidatedLink(
                raw = raw,
                normalized = "",
                kind = LinkKind.INVALID,
                dedupKey = "",
                errorReason = "Empty link"
            )
        }

        val lower = cleaned.lowercase()
        for (scheme in UNSAFE_SCHEMES) {
            if (lower.startsWith(scheme)) {
                return ValidatedLink(
                    raw = raw,
                    normalized = "",
                    kind = LinkKind.INVALID,
                    dedupKey = "",
                    errorReason = "Blocked unsafe URI scheme: ${scheme.removeSuffix(":")}"
                )
            }
        }

        // 1. Magnet link validation
        if (lower.startsWith("magnet:?")) {
            val hash = BTIH_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
            if (hash.isNullOrBlank()) {
                return ValidatedLink(
                    raw = raw,
                    normalized = "",
                    kind = LinkKind.INVALID,
                    dedupKey = "",
                    errorReason = "Magnet URI missing xt=urn:btih infoHash"
                )
            }
            val validHash = HEX_40_REGEX.matches(hash) || BASE32_32_REGEX.matches(hash)
            if (!validHash) {
                return ValidatedLink(
                    raw = raw,
                    normalized = "",
                    kind = LinkKind.INVALID,
                    dedupKey = "",
                    errorReason = "Invalid BitTorrent infoHash length (${hash.length})"
                )
            }
            return ValidatedLink(
                raw = raw,
                normalized = cleaned,
                kind = LinkKind.MAGNET,
                dedupKey = "btih:${hash.lowercase()}"
            )
        }

        // 2. Numeric Nyaa release ID -> resolve against active mirror
        val mirrorBase = sanitizeRaw(activeMirrorBase).trimEnd('/').ifBlank { "https://nyaa.si" }
        if (cleaned.all(Char::isDigit)) {
            val normalized = "$mirrorBase/download/$cleaned.torrent"
            return ValidatedLink(
                raw = raw,
                normalized = normalized,
                kind = LinkKind.TORRENT_HTTP,
                dedupKey = "nyaa_dl:$cleaned"
            )
        }

        // 3. Relative path -> resolve against active mirror
        if (cleaned.startsWith("/")) {
            val safePath = cleaned.replace(" ", "%20")
            val normalized = "$mirrorBase$safePath"
            val isTorrent = safePath.lowercase().contains(".torrent") || safePath.lowercase().contains("/download/")
            val dlId = NYAA_DOWNLOAD_ID_REGEX.find(safePath)?.groupValues?.getOrNull(1)
            val dedupKey = if (dlId != null) "nyaa_dl:$dlId" else "url:${normalized.lowercase()}"
            return ValidatedLink(
                raw = raw,
                normalized = normalized,
                kind = if (isTorrent) LinkKind.TORRENT_HTTP else LinkKind.WEB_HTTP,
                dedupKey = dedupKey
            )
        }

        // 4. Absolute HTTP / HTTPS URL validation
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val spaceEncoded = cleaned.replace(" ", "%20")
            val hostMatch = HTTP_HOST_REGEX.matchEntire(spaceEncoded)
            val host = hostMatch?.groupValues?.getOrNull(1)
            if (host.isNullOrBlank() || host.startsWith(".") || host.endsWith(".") || host.contains("..")) {
                return ValidatedLink(
                    raw = raw,
                    normalized = "",
                    kind = LinkKind.INVALID,
                    dedupKey = "",
                    errorReason = "Malformed HTTP URL host"
                )
            }
            val lowerEncoded = spaceEncoded.lowercase()
            val isTorrent = lowerEncoded.endsWith(".torrent") ||
                lowerEncoded.contains(".torrent?") ||
                lowerEncoded.contains("/download/")
            val dlId = NYAA_DOWNLOAD_ID_REGEX.find(spaceEncoded)?.groupValues?.getOrNull(1)
            val dedupKey = if (dlId != null) "nyaa_dl:$dlId" else "url:${lowerEncoded}"
            return ValidatedLink(
                raw = raw,
                normalized = spaceEncoded,
                kind = if (isTorrent) LinkKind.TORRENT_HTTP else LinkKind.WEB_HTTP,
                dedupKey = dedupKey
            )
        }

        return ValidatedLink(
            raw = raw,
            normalized = "",
            kind = LinkKind.INVALID,
            dedupKey = "",
            errorReason = "Unsupported URI format"
        )
    }

    /**
     * Validates and deduplicates a batch of `(title, rawUri)` pairs while preserving insertion order.
     */
    fun deduplicateBatch(
        items: List<Pair<String, String>>,
        activeMirrorBase: String = "https://nyaa.si"
    ): DeduplicationReport<Pair<String, ValidatedLink>> {
        val seenKeys = mutableSetOf<String>()
        val accepted = mutableListOf<Pair<String, ValidatedLink>>()
        val invalidReasons = mutableListOf<String>()
        var duplicateCount = 0
        var invalidCount = 0

        for ((title, rawUri) in items) {
            val validated = validateAndNormalize(rawUri, activeMirrorBase)
            if (!validated.isValid) {
                invalidCount++
                invalidReasons.add("${title.ifBlank { "Item" }}: ${validated.errorReason ?: "Invalid link"}")
                continue
            }
            if (!seenKeys.add(validated.dedupKey)) {
                duplicateCount++
                continue
            }
            accepted.add(title to validated)
        }

        return DeduplicationReport(
            accepted = accepted,
            duplicateCount = duplicateCount,
            invalidCount = invalidCount,
            invalidReasons = invalidReasons
        )
    }
}
