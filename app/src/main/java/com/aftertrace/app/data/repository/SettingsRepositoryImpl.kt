package com.aftertrace.app.data.repository

import com.aftertrace.app.data.ai.AiService
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.RecentSearchDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.local.dao.TagDao
import com.aftertrace.app.data.prefs.UserPreferences
import com.aftertrace.app.data.remote.ServerConfig
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.domain.model.AppSettings
import com.aftertrace.app.domain.model.Theme
import com.aftertrace.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val preferences: UserPreferences,
    private val secureStore: SecureStore,
    private val aiService: AiService,
    private val memoryDao: MemoryDao,
    private val tagDao: TagDao,
    private val syncQueueDao: SyncQueueDao,
    private val recentSearchDao: RecentSearchDao,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = preferences.settings.onEach { config ->
        // Keep the two singletons that cannot observe DataStore in sync.
        ServerConfig.baseUrl = config.serverUrl
        aiService.configure(config.aiBaseUrl, config.aiModel)
    }

    override suspend fun setTheme(theme: Theme) = preferences.setTheme(theme)
    override suspend fun setDynamicColor(enabled: Boolean) = preferences.setDynamicColor(enabled)

    override suspend fun setServerUrl(url: String) {
        val normalised = ServerConfig.normalise(url)
        preferences.setServerUrl(normalised)
        ServerConfig.baseUrl = normalised
    }

    override suspend fun setAiConfig(baseUrl: String, model: String, apiKey: String) {
        preferences.setAiConfig(baseUrl.trim(), model.trim())
        if (apiKey.isNotBlank()) secureStore.aiApiKey = apiKey.trim()
        aiService.configure(baseUrl.trim(), model.trim())
    }

    override suspend fun clearAiKey() {
        secureStore.aiApiKey = null
        preferences.setAiConfig("", "")
        aiService.configure("", "")
    }

    override suspend fun setSyncEnabled(enabled: Boolean) = preferences.setSyncEnabled(enabled)
    override suspend fun setSyncWifiOnly(enabled: Boolean) = preferences.setSyncWifiOnly(enabled)
    override suspend fun setBiometricEnabled(enabled: Boolean) {
        preferences.setBiometricEnabled(enabled)
        secureStore.biometricEnabled = enabled
    }
    override suspend fun setVaultAutoLock(seconds: Int) = preferences.setVaultAutoLock(seconds)
    override suspend fun setAnalyticsOptIn(enabled: Boolean) = preferences.setAnalyticsOptIn(enabled)

    override suspend fun clearAllLocalData() {
        memoryDao.deleteAll()
        tagDao.deleteAll()
        syncQueueDao.clear()
        recentSearchDao.clear()
        preferences.clear()
        secureStore.clearSession()
    }
}
