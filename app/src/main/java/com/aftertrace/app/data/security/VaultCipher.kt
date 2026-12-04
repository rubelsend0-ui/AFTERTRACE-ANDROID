package com.aftertrace.app.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Field-level encryption for private memories.
 *
 * The AES-256-GCM key is generated inside the Android Keystore and never leaves
 * it, so an attacker with a copy of the database file (root, ADB backup, a
 * stolen unlocked device with a cloned file) still cannot read vault content.
 * The IV is stored alongside each ciphertext; the GCM tag provides integrity.
 *
 * What this does *not* do: it does not encrypt the whole SQLite file. That
 * limitation is stated in the UI and in SECURITY.md rather than glossed over.
 */
@Singleton
class VaultCipher @Inject constructor(@Suppress("unused") private val secureStore: SecureStore) {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun key(): SecretKey {
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val payload = cipher.iv + cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(ciphertext: String): String {
        if (ciphertext.isEmpty()) return ""
        val payload = Base64.decode(ciphertext, Base64.NO_WRAP)
        if (payload.size <= IV_SIZE) return ""
        val iv = payload.copyOfRange(0, IV_SIZE)
        val body = payload.copyOfRange(IV_SIZE, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(body), Charsets.UTF_8)
    }

    fun isEncrypted(value: String?): Boolean = !value.isNullOrBlank() && value.startsWith(ENCRYPTED_PREFIX)

    fun seal(plaintext: String): String = ENCRYPTED_PREFIX + encrypt(plaintext)

    fun open(value: String): String =
        if (isEncrypted(value)) decrypt(value.removePrefix(ENCRYPTED_PREFIX)) else value

    fun deleteKey() {
        runCatching { keyStore.deleteEntry(KEY_ALIAS) }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aftertrace_vault_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val TAG_BITS = 128
        const val ENCRYPTED_PREFIX = "v1:"
    }
}
