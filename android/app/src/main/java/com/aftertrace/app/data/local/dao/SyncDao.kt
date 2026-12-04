package com.aftertrace.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.aftertrace.app.data.local.entity.RecentSearchEntity
import com.aftertrace.app.data.local.entity.SyncQueueEntity
import com.aftertrace.app.data.local.entity.VaultEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncQueueDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: SyncQueueEntity): Long

    @Query("SELECT * FROM sync_queue WHERE nextAttemptAt <= :now ORDER BY createdAt ASC LIMIT :limit")
    suspend fun due(now: Long = System.currentTimeMillis(), limit: Int = 100): List<SyncQueueEntity>

    @Query("UPDATE sync_queue SET attempts = attempts + 1, lastError = :error, nextAttemptAt = :nextAttemptAt WHERE id = :id")
    suspend fun markAttempt(id: Long, error: String?, nextAttemptAt: Long)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("DELETE FROM sync_queue")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM sync_queue")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface RecentSearchDao {

    @Upsert
    suspend fun remember(search: RecentSearchEntity)

    @Query("SELECT * FROM recent_searches ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 8): Flow<List<RecentSearchEntity>>

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun forget(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clear()

    @Query("DELETE FROM recent_searches WHERE query NOT IN (SELECT query FROM recent_searches ORDER BY usedAt DESC LIMIT 30)")
    suspend fun trim()
}

@Dao
interface VaultDao {

    @Insert
    suspend fun record(event: VaultEventEntity)

    @Query("SELECT * FROM vault_events ORDER BY at DESC LIMIT :limit")
    suspend fun recent(limit: Int = 20): List<VaultEventEntity>

    @Query("DELETE FROM vault_events")
    suspend fun clear()
}
