package com.aftertrace.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.aftertrace.app.data.local.entity.CollectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    @Upsert
    suspend fun upsert(collection: CollectionEntity)

    @Upsert
    suspend fun upsertAll(collections: List<CollectionEntity>)

    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): CollectionEntity?

    @Query("SELECT COUNT(*) FROM memories WHERE collectionId = :id AND isDeleted = 0")
    suspend fun countMemories(id: String): Int

    @Query("UPDATE memories SET collectionId = NULL, pendingSync = 1 WHERE collectionId = :id")
    suspend fun detachMemories(id: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM collections WHERE pendingSync = 1")
    suspend fun pendingSync(): List<CollectionEntity>
}
