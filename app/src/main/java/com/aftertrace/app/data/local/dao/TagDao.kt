package com.aftertrace.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.aftertrace.app.data.local.entity.MemoryTagCrossRef
import com.aftertrace.app.data.local.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Upsert
    suspend fun upsertAll(tags: List<TagEntity>)

    @Upsert
    suspend fun link(refs: List<MemoryTagCrossRef>)

    @Query("DELETE FROM memory_tags WHERE memoryId = :memoryId")
    suspend fun unlinkMemory(memoryId: String)

    @Transaction
    suspend fun syncLinks(memoryId: String, tagNames: List<String>, now: Long = System.currentTimeMillis()) {
        unlinkMemory(memoryId)
        if (tagNames.isEmpty()) return
        upsertAll(tagNames.map { TagEntity(name = it, lastUsedAt = now) })
        link(tagNames.map { MemoryTagCrossRef(memoryId = memoryId, tagName = it) })
    }

    @Query(
        """
        SELECT tags.name AS label, COUNT(memory_tags.memoryId) AS total
        FROM tags LEFT JOIN memory_tags ON tags.name = memory_tags.tagName
        GROUP BY tags.name ORDER BY total DESC, tags.name ASC LIMIT 100
        """
    )
    fun observeTagCounts(): Flow<List<CountRow>>

    @Query("SELECT name FROM tags ORDER BY lastUsedAt DESC LIMIT :limit")
    fun observeRecentTags(limit: Int = 20): Flow<List<String>>

    @Query("SELECT tagName FROM memory_tags WHERE memoryId = :memoryId ORDER BY tagName")
    suspend fun tagsFor(memoryId: String): List<String>

    @Query("DELETE FROM tags WHERE name = :name")
    suspend fun delete(name: String)

    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}
