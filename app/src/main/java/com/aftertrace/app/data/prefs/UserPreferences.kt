package com.aftertrace.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aftertrace.app.data.remote.ServerConfig
import com.aftertrace.app.domain.model.AppSettings
import com.aftertrace.app.domain.model.Theme
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aftertrace_prefs")

/**
 * Non-secret preferences. Secrets (tokens, API keys, PIN hash) live in
 * [com.aftertrace.app.data.security.SecureStore] instead.
 */
@Singleton
class UserPreferences @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SERVER_URL = stringPreferencesKey("server_url")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val SYNC_WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val VAULT_TTL = intPreferencesKey("vault_auto_lock_seconds")
        val AI_CATEGORISATION = booleanPreferencesKey("ai_categorisation")
        val AI_SUMMARIES = booleanPreferencesKey("ai_summaries")
        val ANALYTICS = booleanPreferencesKey("analytics_opt_in")
        val LAST_SYNC = longPreferencesKey("last_sync_at")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }

    val serverUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.SERVER_URL]?.takeIf { it.isNotBlank() } ?: ServerConfig.DEFAULT_BASE_URL
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            theme = when (prefs[Keys.THEME]) {
                "light" -> Theme.LIGHT
                "dark" -> Theme.DARK
                else -> Theme.SYSTEM
            },
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            serverUrl = prefs[Keys.SERVER_URL] ?: ServerConfig.DEFAULT_BASE_URL,
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "",
            syncEnabled = prefs[Keys.SYNC_ENABLED] ?: true,
            syncWifiOnly = prefs[Keys.SYNC_WIFI_ONLY] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            vaultAutoLockSeconds = prefs[Keys.VAULT_TTL] ?: 60,
            aiCategorisation = prefs[Keys.AI_CATEGORISATION] ?: true,
            aiSummaries = prefs[Keys.AI_SUMMARIES] ?: true,
            analyticsOptIn = prefs[Keys.ANALYTICS] ?: false,
        )
    }

    val lastSyncAt: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_SYNC] ?: 0L }

    /** Stable per-install identifier used only to label sync pushes. */
    suspend fun deviceId(): String {
        var value: String? = null
        context.dataStore.edit { prefs ->
            value = prefs[Keys.DEVICE_ID] ?: UUID.randomUUID().toString().also {
                prefs[Keys.DEVICE_ID] = it
            }
        }
        return value ?: UUID.randomUUID().toString()
    }

    suspend fun setTheme(theme: Theme) = edit { it[Keys.THEME] = theme.name.lowercase() }
    suspend fun setDynamicColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setServerUrl(url: String) = edit { it[Keys.SERVER_URL] = ServerConfig.normalise(url) }
    suspend fun setAiConfig(baseUrl: String, model: String) = edit {
        it[Keys.AI_BASE_URL] = baseUrl
        it[Keys.AI_MODEL] = model
    }
    suspend fun setSyncEnabled(enabled: Boolean) = edit { it[Keys.SYNC_ENABLED] = enabled }
    suspend fun setSyncWifiOnly(enabled: Boolean) = edit { it[Keys.SYNC_WIFI_ONLY] = enabled }
    suspend fun setBiometricEnabled(enabled: Boolean) = edit { it[Keys.BIOMETRIC] = enabled }
    suspend fun setVaultAutoLock(seconds: Int) = edit { it[Keys.VAULT_TTL] = seconds }
    suspend fun setAiCategorisation(enabled: Boolean) = edit { it[Keys.AI_CATEGORISATION] = enabled }
    suspend fun setAiSummaries(enabled: Boolean) = edit { it[Keys.AI_SUMMARIES] = enabled }
    suspend fun setAnalyticsOptIn(enabled: Boolean) = edit { it[Keys.ANALYTICS] = enabled }
    suspend fun setLastSyncAt(at: Long) = edit { it[Keys.LAST_SYNC] = at }
    suspend fun setOnboarded() = edit { it[Keys.ONBOARDED] = true }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
