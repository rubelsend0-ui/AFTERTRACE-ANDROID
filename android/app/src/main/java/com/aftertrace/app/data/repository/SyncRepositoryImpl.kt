package com.aftertrace.app.data.repository

import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.prefs.UserPreferences
import com.aftertrace.app.data.remote.AftertraceApi
import com.aftertrace.app.data.remote.dto.SyncPushRequestDto
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.SyncReport
import com.aftertrace.app.domain.repository.SyncRepository
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Two-way sync against the FastAPI backend.
 *
 * Order matters: push local changes first, then pull, so the pull response
 * already reflects what this device just wrote. The server applies
 * last-write-wins on `updated_at`; a row it rejects comes back inside
 * `conflicts`, and the local copy is overwritten with the authoritative version.
 */
@Singleton
class SyncRepositoryImpl @Inject constructor(
    private val api: AftertraceApi,
    private val memoryDao: MemoryDao,
    private val syncQueueDao: SyncQueueDao,
    private val mapper: MemoryMapper,
    private val secureStore: SecureStore,
    private val preferences: UserPreferences,
    private val io: CoroutineDispatcher,
) : SyncRepository {

    override fun observePendingCount(): Flow<Int> = syncQueueDao.observePendingCount()

    override suspend fun syncNow(): Result<SyncReport> = withContext(io) {
        runCatching {
            if (!secureStore.hasSession) throw AppFailure.Unauthorised()
            val pending = memoryDao.pendingSync(200)
            var pushed = 0
            var conflicts = 0
            var duplicates = 0

            if (pending.isNotEmpty()) {
                val deviceId = preferences.deviceId()
                val since = memoryDao.maxServerTimestamp()?.takeIf { it > 0 }
                    ?.let { Instant.ofEpochMilli(it).toString() }
                val response = api.push(
                    SyncPushRequestDto(
                        items = pending.map(mapper::toSyncItem),
                        since = since,
                        deviceId = deviceId,
                    )
                )
                if (!response.isSuccessful) throw AppFailure.Server(response.code())
                val body = response.body() ?: throw AppFailure.Server(response.code())
                pushed = body.accepted.size
                conflicts = body.conflicts.size
                duplicates = body.duplicates.size

                // Anything the server accepted is now authoritative for this device.
                val acceptedIds = body.accepted.toSet()
                pending.filter { it.clientId in acceptedIds }.forEach { entity ->
                    memoryDao.markSynced(entity.id, System.currentTimeMillis(), null, entity.version)
                }

                // Server-wins conflicts overwrite the local row so the UI stays truthful.
                body.conflicts.forEach { conflict ->
                    val serverRow = conflict.server ?: return@forEach
                    val local = memoryDao.findByClientId(conflict.clientId) ?: return@forEach
                    memoryDao.upsert(mapper.fromDto(serverRow, existing = local))
                }

                // Duplicates: adopt the server's row and drop the local duplicate.
                body.duplicates.forEach { clientId ->
                    val local = memoryDao.findByClientId(clientId) ?: return@forEach
                    memoryDao.hardDelete(local.id)
                }

                body.pulled.forEach { dto ->
                    val existing = memoryDao.findByClientId(dto.clientId)
                    memoryDao.upsert(mapper.fromDto(dto, existing))
                }
                body.tombstones.forEach { clientId ->
                    memoryDao.findByClientId(clientId)?.let { memoryDao.hardDelete(it.id) }
                }
            }

            val pulled = pullInternal()
            syncQueueDao.clear()
            preferences.setLastSyncAt(System.currentTimeMillis())
            SyncReport(pushed = pushed, pulled = pulled, conflicts = conflicts, duplicates = duplicates)
        }.recoverCatching { error ->
            throw when (error) {
                is IOException -> AppFailure.Network()
                else -> error
            }
        }
    }

    override suspend fun pushPending(): Result<Unit> = withContext(io) {
        runCatching {
            val pending = memoryDao.pendingSync(100)
            if (pending.isEmpty()) return@runCatching
            val response = api.push(SyncPushRequestDto(items = pending.map(mapper::toSyncItem)))
            if (!response.isSuccessful) throw AppFailure.Server(response.code())
            response.body()?.accepted?.toSet()?.let { accepted ->
                pending.filter { it.clientId in accepted }.forEach {
                    memoryDao.markSynced(it.id, System.currentTimeMillis(), null, it.version)
                }
            }
            Unit
        }
    }

    override suspend fun pullRemote(): Result<Int> = withContext(io) {
        runCatching { pullInternal() }
    }

    private suspend fun pullInternal(): Int {
        var since = memoryDao.maxServerTimestamp()?.takeIf { it > 0 }
            ?.let { Instant.ofEpochMilli(it).toString() }
        var total = 0
        var guard = 0
        while (guard++ < 10) {
            val response = api.pull(since = since, limit = 100)
            if (!response.isSuccessful) throw AppFailure.Server(response.code())
            val body = response.body() ?: break
            body.items.forEach { dto ->
                val existing = memoryDao.findByClientId(dto.clientId)
                memoryDao.upsert(mapper.fromDto(dto, existing))
                total++
            }
            body.tombstones.forEach { clientId ->
                memoryDao.findByClientId(clientId)?.let { memoryDao.hardDelete(it.id) }
            }
            if (!body.hasMore) break
            since = body.serverTime.takeIf { it.isNotBlank() } ?: since
        }
        return total
    }

    /** Convenience for the share receiver: capture then sync in the background. */
    suspend fun pushSingle(memory: Memory) {
        runCatching { pushPending() }
    }
}
