package com.aniflow.core.common.torrent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StorageSafetyGuardTest {

    @Test
    fun checkFreeSpace_enforcesRequiredPlusSafetyMargin() {
        val ok = StorageSafetyGuard.checkFreeSpace(
            requiredBytes = 500L * 1024 * 1024,
            availableBytes = 2_000L * 1024 * 1024
        )
        assertTrue(ok.isAllowed)

        val low = StorageSafetyGuard.checkFreeSpace(
            requiredBytes = 1_500L * 1024 * 1024,
            availableBytes = 1_600L * 1024 * 1024,
            safetyMarginBytes = 250L * 1024 * 1024
        )
        assertFalse(low.isAllowed)
        assertTrue(low.reasons.isNotEmpty())
    }

    @Test
    fun validatesPathsBlocksDangerousExtensionsAndFlagsPartialFiles() {
        val root = File("/tmp/nyaaflow_test_root")
        val unsafe = StorageSafetyGuard.validateTorrentFilePaths(root, listOf("../../etc/passwd"))
        assertFalse(unsafe.isAllowed)

        val exeWarning = StorageSafetyGuard.validateTorrentFilePaths(root, listOf("Show/setup.exe"))
        assertTrue(exeWarning.isAllowed)
        assertTrue(exeWarning.warnings.isNotEmpty())

        assertTrue(StorageSafetyGuard.isDangerousFile("bonus.bat"))
        assertTrue(StorageSafetyGuard.isDangerousFile("crack.apk"))
        assertFalse(StorageSafetyGuard.isDangerousFile("Episode 01.mkv"))
        assertTrue(StorageSafetyGuard.isPartialFile("Episode 01.mkv.!qB"))
        assertTrue(StorageSafetyGuard.isPartialFile("movie.part"))
        assertFalse(StorageSafetyGuard.isPartialFile("movie.mkv"))
    }

    @Test
    fun validateRemoteServerUrl_warnsOnPublicHttpAndAllowsLan() {
        assertTrue(StorageSafetyGuard.validateRemoteServerUrl("http://192.168.1.50:8080").warnings.isEmpty())
        assertTrue(StorageSafetyGuard.validateRemoteServerUrl("https://seedbox.example.com").warnings.isEmpty())
        assertTrue(StorageSafetyGuard.validateRemoteServerUrl("http://seedbox.example.com").warnings.isNotEmpty())
        assertFalse(StorageSafetyGuard.validateRemoteServerUrl("ftp://bad.host").isAllowed)
    }
}
