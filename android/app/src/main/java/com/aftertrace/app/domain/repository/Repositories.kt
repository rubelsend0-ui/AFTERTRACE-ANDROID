package com.aftertrace.app.domain.repository

import com.aftertrace.app.domain.model.AppSettings
import com.aftertrace.app.domain.model.Collection
import com.aftertrace.app.domain.model.Connection
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.model.MemoryInsight
import com.aftertrace.app.domain.model.SearchHit
import com.aftertrace.app.domain.model.SearchQuery
import com.aftertrace.app.domain.model.Tag
import com.aftertrace.app.domain.model.UserSession
import kotlinx.coroutines.flow.Flow

interface MemoryRepository {
    fun observeRecent(limit: Int = 40): Flow<List<Memory>>
    fun observeFavourites(): Flow<List<Memory>>
    fun observePrivate(): Flow<List<Memory>>
    fun observeInCollection(collectionId: String): Flow<List<Memory>>
    fun observeTotal(): Flow<Int>
    fun observeCategoryCounts(): Flow<List<Pair<String, Int>>>
    fun observeDomainCounts(): Flow<List<Pair<String, Int>>>
    fun observeTypeCounts(): Flow<List<Pair<String, Int>>>

    suspend fun get(id: String): Memory?
    suspend fun capture(draft: MemoryDraft): Result<Memory>
    suspend fun update(memory: Memory): Result<Unit>
    suspend fun setFavourite(id: String, favourite: Boolean)
    suspend fun delete(id: String)
    suspend fun restore(id: String)
    suspend fun timelinePage(before: Long, limit: Int = 30): List<Memory>
    suspend fun forgottenGems(olderThanDays: Long = 45, limit: Int = 8): List<Memory>
    suspend fun connections(forId: String, limit: Int = 6): List<Connection>
    suspend fun insightsFor(id: String): Result<MemoryInsight>
    suspend fun refreshMetadata(id: String): Result<Unit>
}

interface SearchRepository {
    fun observeRecentSearches(): Flow<List<String>>
    suspend fun search(query: SearchQuery): List<SearchHit>
    suspend fun suggestions(prefix: String): List<String>
    suspend fun rememberSearch(text: String, semantic: Boolean)
    suspend fun clearHistory()
}

interface CollectionRepository {
    fun observeAll(): Flow<List<Collection>>
    suspend fun create(name: String, description: String, color: String, isPrivate: Boolean): Result<Collection>
    suspend fun rename(id: String, name: String): Result<Unit>
    suspend fun delete(id: String)
    suspend fun addMemory(collectionId: String, memoryId: String)
}

interface TagRepository {
    fun observeTags(): Flow<List<Tag>>
    fun observeRecentTags(limit: Int = 20): Flow<List<String>>
}

interface AuthRepository {
    val session: Flow<UserSession?>
    suspend fun register(email: String, password: String, displayName: String): Result<UserSession>
    suspend fun login(email: String, password: String): Result<UserSession>
    suspend fun logout(allDevices: Boolean = false)
    suspend fun refreshSession(): Result<UserSession>
    suspend fun deleteAccount(password: String): Result<Unit>
    suspend fun exportData(): Result<String>
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setTheme(theme: com.aftertrace.app.domain.model.Theme)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setServerUrl(url: String)
    suspend fun setAiConfig(baseUrl: String, model: String, apiKey: String)
    suspend fun clearAiKey()
    suspend fun setSyncEnabled(enabled: Boolean)
    suspend fun setSyncWifiOnly(enabled: Boolean)
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setVaultAutoLock(seconds: Int)
    suspend fun setAnalyticsOptIn(enabled: Boolean)
    suspend fun clearAllLocalData()
}

interface SyncRepository {
    suspend fun syncNow(): Result<SyncReport>
    fun observePendingCount(): Flow<Int>
    suspend fun pushPending(): Result<Unit>
    suspend fun pullRemote(): Result<Int>
}

data class SyncReport(
    val pushed: Int,
    val pulled: Int,
    val conflicts: Int,
    val duplicates: Int,
    val at: Long = System.currentTimeMillis(),
)
