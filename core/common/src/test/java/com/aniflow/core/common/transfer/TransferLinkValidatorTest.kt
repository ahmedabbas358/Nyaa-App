package com.aniflow.core.common.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferLinkValidatorTest {

    @Test
    fun validateMagnetHex40_succeedsAndComputesNormalizedDedupKey() {
        val hash = "0123456789ABCDEF0123456789ABCDEF01234567"
        val res = TransferLinkValidator.validateAndNormalize("magnet:?xt=urn:btih:$hash&dn=Test+Show")
        assertTrue(res.isValid)
        assertEquals(LinkKind.MAGNET, res.kind)
        assertEquals("btih:${hash.lowercase()}", res.dedupKey)
    }

    @Test
    fun validateMagnetBase32_succeeds() {
        val base32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val res = TransferLinkValidator.validateAndNormalize("magnet:?xt=urn:btih:$base32")
        assertTrue(res.isValid)
        assertEquals(LinkKind.MAGNET, res.kind)
        assertEquals("btih:${base32.lowercase()}", res.dedupKey)
    }

    @Test
    fun validateMagnetInvalidHash_fails() {
        val res = TransferLinkValidator.validateAndNormalize("magnet:?xt=urn:btih:12345")
        assertFalse(res.isValid)
        assertEquals(LinkKind.INVALID, res.kind)
    }

    @Test
    fun validateMagnetMissingBtih_fails() {
        val res = TransferLinkValidator.validateAndNormalize("magnet:?dn=NoHashHere")
        assertFalse(res.isValid)
        assertEquals(LinkKind.INVALID, res.kind)
    }

    @Test
    fun validateUnsafeSchemes_areRejected() {
        val samples = listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "data:text/html,<script>x</script>",
            "content://com.example/secret",
            "intent://scan/#Intent;scheme=zxing;end"
        )
        for (sample in samples) {
            val res = TransferLinkValidator.validateAndNormalize(sample)
            assertFalse("Should reject $sample", res.isValid)
            assertEquals(LinkKind.INVALID, res.kind)
        }
    }

    @Test
    fun validateRelativeAndNumericTorrentIds_resolveAgainstActiveMirror() {
        val fromId = TransferLinkValidator.validateAndNormalize("1890123", "https://nyaa.land/")
        assertTrue(fromId.isValid)
        assertEquals(LinkKind.TORRENT_HTTP, fromId.kind)
        assertEquals("https://nyaa.land/download/1890123.torrent", fromId.normalized)
        assertEquals("nyaa_dl:1890123", fromId.dedupKey)

        val fromPath = TransferLinkValidator.validateAndNormalize("/download/1890123.torrent", "https://nyaa.si")
        assertTrue(fromPath.isValid)
        assertEquals(LinkKind.TORRENT_HTTP, fromPath.kind)
        assertEquals("nyaa_dl:1890123", fromPath.dedupKey)
    }

    @Test
    fun validateHttpUrl_stripsControlCharsAndEncodesSpaces() {
        val raw = " \u200B\u2066https://nyaa.si/view/12345\n\t"
        val res = TransferLinkValidator.validateAndNormalize(raw)
        assertTrue(res.isValid)
        assertEquals(LinkKind.WEB_HTTP, res.kind)
        assertEquals("https://nyaa.si/view/12345", res.normalized)

        val withSpace = TransferLinkValidator.validateAndNormalize("https://example.com/my file.torrent")
        assertTrue(withSpace.isValid)
        assertEquals(LinkKind.TORRENT_HTTP, withSpace.kind)
        assertEquals("https://example.com/my%20file.torrent", withSpace.normalized)
    }

    @Test
    fun deduplicateBatch_preservesOrderAndCountsDuplicatesAndInvalids() {
        val hashA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val hashB = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val items = listOf(
            "Ep 1" to "magnet:?xt=urn:btih:$hashA&dn=Ep1",
            "Ep 1 Dup" to "magnet:?xt=urn:btih:${hashA.uppercase()}&dn=Ep1Duplicate",
            "Bad" to "javascript:void(0)",
            "Ep 2" to "magnet:?xt=urn:btih:$hashB&dn=Ep2",
            "Ep 3 File" to "/download/999.torrent",
            "Ep 3 Mirror Dup" to "https://nyaa.land/download/999.torrent"
        )
        val report = TransferLinkValidator.deduplicateBatch(items, "https://nyaa.si")
        assertEquals(3, report.accepted.size)
        assertEquals(listOf("Ep 1", "Ep 2", "Ep 3 File"), report.accepted.map { it.first })
        assertEquals(2, report.duplicateCount)
        assertEquals(1, report.invalidCount)
        assertEquals(1, report.invalidReasons.size)
    }

    @Test
    fun exponentialBackoffPolicy_computesExpectedCurveAndRetryableCodes() {
        val policy = ExponentialBackoffPolicy(baseDelayMs = 500L, multiplier = 2.5, maxDelayMs = 6_000L, maxAttempts = 3)
        assertEquals(500L, policy.delayForAttempt(0))
        assertEquals(1250L, policy.delayForAttempt(1))
        assertEquals(3125L, policy.delayForAttempt(2))
        assertEquals(6000L, policy.delayForAttempt(5))

        assertTrue(policy.isRetryableHttpCode(408))
        assertTrue(policy.isRetryableHttpCode(429))
        assertTrue(policy.isRetryableHttpCode(500))
        assertTrue(policy.isRetryableHttpCode(503))
        assertFalse(policy.isRetryableHttpCode(404))
        assertFalse(policy.isRetryableHttpCode(403))
        assertFalse(policy.isRetryableHttpCode(200))
    }
}
