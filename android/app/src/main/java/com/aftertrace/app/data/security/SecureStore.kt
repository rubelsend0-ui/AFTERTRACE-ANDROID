package com.aftertrace.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Token and secret storage.
 *
 * Values live in an EncryptedSharedPreferences file whose master key is held in
 * the Android Keystore (hardware-backed where the device supports it). Nothing
 * here is ever written to logs, exported in backups, or included in analytics.
 */
@Singleton
class SecureStore @Inject constructor(@ApplicationContext context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS, null)
        private set(value) = prefs.edit().putString(KEY_ACCESS, value).apply()

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH, null)
        private set(value) = prefs.edit().putString(KEY_REFRESH, value).apply()

    var userId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        private set(value) = prefs.edit().putString(KEY_USER_ID, value).apply()

    var email: String?
        get() = prefs.getString(KEY_EMAIL, null)
        private set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    var displayName: String?
        get() = prefs.getString(KEY_NAME, null)
        private set(value) = prefs.edit().putString(KEY_NAME, value).apply()

    val hasSession: Boolean
        get() = !accessToken.isNullOrBlank()

    fun saveSession(
        access: String,
        refresh: String?,
        expiresAt: String?,
        userId: String?,
        email: String?,
        displayName: String?,
    ) {
        prefs.edit().apply {
            putString(KEY_ACCESS, access)
            refresh?.let { putString(KEY_REFRESH, it) }
            expiresAt?.let { putString(KEY_EXPIRES, it) }
            userId?.let { putString(KEY_USER_ID, it) }
            email?.let { putString(KEY_EMAIL, it) }
            displayName?.let { putString(KEY_NAME, it) }
        }.apply()
    }

    fun saveTokens(access: String, refresh: String?, expiresAt: String?) {
        prefs.edit().apply {
            putString(KEY_ACCESS, access)
            refresh?.let { putString(KEY_REFRESH, it) }
            expiresAt?.let { putString(KEY_EXPIRES, it) }
        }.apply()
    }

    // ---- AI provider key (never sent anywhere except the configured provider) ----
    var aiApiKey: String?
        get() = prefs.getString(KEY_AI, null)
        set(value) = prefs.edit().putString(KEY_AI, value).apply()

    // ---- Vault PIN: only a salted hash is stored, never the PIN ----
    fun savePinHash(hash: String, salt: String) {
        prefs.edit().putString(KEY_PIN_HASH, hash).putString(KEY_PIN_SALT, salt).apply()
    }

    val pinHash: String? get() = prefs.getString(KEY_PIN_HASH, null)
    val pinSalt: String? get() = prefs.getString(KEY_PIN_SALT, null)
    val hasPin: Boolean get() = !pinHash.isNullOrBlank()

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_EXPIRES)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .apply()
    }

    /** Wipes everything, used when an account is deleted or the user signs out fully. */
    fun wipe() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val FILE_NAME = "aftertrace_secure_prefs"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_EXPIRES = "access_expires_at"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_NAME = "display_name"
        private const val KEY_AI = "ai_api_key"
        private const val KEY_PIN_HASH = "vault_pin_hash"
        private const val KEY_PIN_SALT = "vault_pin_salt"
        private const val KEY_BIOMETRIC = "biometric_enabled"
    }
}
