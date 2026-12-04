package com.aftertrace.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.aftertrace.app.data.local.entity.MemoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {

    @Upsert
    suspend fun upsert(memory: MemoryEntity)

    @Upsert
    suspend fun upsertAll(memories: List<MemoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(memory: MemoryEntity): Long

    @Query("SELECT * FROM memories WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): MemoryEntity?

    @Query("SELECT * FROM memories WHERE clientId = :clientId LIMIT 1")
    suspend fun findByClientId(clientId: String): MemoryEntity?

    @Query("SELECT * FROM memories WHERE contentHash = :hash AND isDeleted = 0 LIMIT 1")
    suspend fun findByContentHash(hash: String): MemoryEntity?

    // ---- Home / feeds ---------------------------------------------------
    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 40): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavourites(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 1 ORDER BY createdAt DESC")
    fun observePrivate(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun pagePublic(limit: Int, offset: Int): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 AND createdAt <= :before ORDER BY createdAt DESC LIMIT :limit")
    suspend fun timelinePage(before: Long, limit: Int): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 AND createdAt BETWEEN :from AND :to ORDER BY createdAt DESC LIMIT :limit")
    suspend fun timelineBetween(from: Long, to: Long, limit: Int): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND collectionId = :collectionId ORDER BY createdAt DESC")
    fun observeInCollection(collectionId: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 AND category = :category ORDER BY createdAt DESC LIMIT :limit")
    fun observeByCategory(category: String, limit: Int = 60): Flow<List<MemoryEntity>>

    // ---- Full-text search (works offline) -------------------------------
    @Query(
        """
        SELECT memories.* FROM memories
        JOIN memory_fts ON memories.rowid = memory_fts.rowid
        WHERE memory_fts MATCH :query AND memories.isDeleted = 0 AND memories.isPrivate = 0
        ORDER BY memories.createdAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchFts(query: String, limit: Int = 60): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 ORDER BY createdAt DESC LIMIT 400")
    suspend fun candidatesForSemanticSearch(): List<MemoryEntity>

    // ---- Mutation -------------------------------------------------------
    @Query("UPDATE memories SET isFavorite = :favorite, updatedAt = :now, pendingSync = 1, version = version + 1 WHERE id = :id")
    suspend fun setFavourite(id: String, favorite: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE memories SET isDeleted = 1, updatedAt = :now, pendingSync = 1, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE memories SET isDeleted = 0, updatedAt = :now, pendingSync = 1, version = version + 1 WHERE id = :id")
    suspend fun restore(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE memories SET syncedAt = :now, pendingSync = 0, serverId = COALESCE(:serverId, serverId), version = :version WHERE id = :id")
    suspend fun markSynced(id: String, now: Long, serverId: String?, version: Int)

    @Query("UPDATE memories SET pendingSync = 1 WHERE id = :id")
    suspend fun markPending(id: String)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()

    // ---- Sync helpers ---------------------------------------------------
    @Query("SELECT * FROM memories WHERE pendingSync = 1 ORDER BY updatedAt ASC LIMIT :limit")
    suspend fun pendingSync(limit: Int = 200): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE updatedAt > :since ORDER BY updatedAt ASC")
    suspend fun changedSince(since: Long): List<MemoryEntity>

    @Query("SELECT MAX(serverUpdatedAt) FROM memories")
    suspend fun maxServerTimestamp(): Long?

    // ---- Stats ----------------------------------------------------------
    @Query("SELECT COUNT(*) FROM memories WHERE isDeleted = 0")
    fun observeTotal(): Flow<Int>

    @Query("SELECT COUNT(*) FROM memories WHERE isDeleted = 0 AND isPrivate = 0")
    fun observePublicTotal(): Flow<Int>

    @Query("SELECT category AS label, COUNT(*) AS total FROM memories WHERE isDeleted = 0 GROUP BY category ORDER BY total DESC")
    fun observeCategoryCounts(): Flow<List<CountRow>>

    @Query("SELECT domain AS label, COUNT(*) AS total FROM memories WHERE isDeleted = 0 AND domain IS NOT NULL GROUP BY domain ORDER BY total DESC LIMIT 12")
    fun observeDomainCounts(): Flow<List<CountRow>>

    @Query("SELECT contentType AS label, COUNT(*) AS total FROM memories WHERE isDeleted = 0 GROUP BY contentType ORDER BY total DESC")
    fun observeTypeCounts(): Flow<List<CountRow>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND isPrivate = 0 AND createdAt <= :before ORDER BY createdAt ASC LIMIT :limit")
    suspend fun olderThan(before: Long, limit: Int): List<MemoryEntity>

    @Transaction
    suspend fun replaceAll(memories: List<MemoryEntity>) {
        deleteAll()
        upsertAll(memories)
    }
}

/** Generic (label, total) projection for the insight charts. */
data class CountRow(val label: String, val total: Int)
