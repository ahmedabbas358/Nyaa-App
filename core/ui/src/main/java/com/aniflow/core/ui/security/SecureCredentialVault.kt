package com.aniflow.core.ui.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware/Android Keystore-backed AES-256-GCM secret vault (Section 16).
 * Encrypts OAuth tokens (MAL access/refresh tokens) and remote server credentials
 * (qBittorrent password, Aria2 RPC secret) at rest without external dependencies.
 */
class SecureCredentialVault private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(VAULT_PREFS, Context.MODE_PRIVATE)

    fun putSecret(key: String, plainValue: String) {
        if (plainValue.isBlank()) {
            prefs.edit().remove(key).apply()
            return
        }
        val encrypted = runCatching { encryptAesGcm(plainValue) }.getOrNull()
        if (encrypted != null) {
            prefs.edit().putString(key, ENCRYPTED_PREFIX + encrypted).apply()
        }
    }

    fun getSecret(key: String): String {
        val stored = prefs.getString(key, null) ?: return ""
        if (!stored.startsWith(ENCRYPTED_PREFIX)) return ""
        val payload = stored.removePrefix(ENCRYPTED_PREFIX)
        return runCatching { decryptAesGcm(payload) }.getOrDefault("")
    }

    fun migrateFromPlaintextIfPresent(key: String, legacyPlainValue: String): String {
        val existing = getSecret(key)
        if (existing.isNotBlank()) return existing
        if (legacyPlainValue.isNotBlank()) {
            putSecret(key, legacyPlainValue)
            return legacyPlainValue
        }
        return ""
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    fun isKeystoreBacked(): Boolean = runCatching { getOrCreateSecretKey() != null }.getOrDefault(false)

    private fun encryptAesGcm(plainText: String): String {
        val key = getOrCreateSecretKey() ?: error("Keystore unavailable")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptAesGcm(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 2) return ""
        val ivLen = combined[0].toInt() and 0xFF
        if (combined.size <= 1 + ivLen) return ""
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
        val key = getOrCreateSecretKey() ?: error("Keystore unavailable")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    companion object {
        private const val VAULT_PREFS = "nyaaflow_secure_vault"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "nyaaflow_vault_aes256_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENCRYPTED_PREFIX = "enc:v1:"

        @Volatile
        private var instance: SecureCredentialVault? = null

        fun getInstance(context: Context): SecureCredentialVault =
            instance ?: synchronized(this) {
                instance ?: SecureCredentialVault(context.applicationContext).also { instance = it }
            }
    }
}
