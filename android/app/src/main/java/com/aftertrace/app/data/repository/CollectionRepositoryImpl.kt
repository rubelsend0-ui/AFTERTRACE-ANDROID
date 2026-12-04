package com.aftertrace.app.data.repository

import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.data.local.dao.CollectionDao
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.local.dao.TagDao
import com.aftertrace.app.data.local.entity.CollectionEntity
import com.aftertrace.app.data.local.entity.SyncQueueEntity
import com.aftertrace.app.domain.model.Collection
import com.aftertrace.app.domain.model.Tag
import com.aftertrace.app.domain.repository.CollectionRepository
import com.aftertrace.app.domain.repository.TagRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class CollectionRepositoryImpl @Inject constructor(
    private val collectionDao: CollectionDao,
    private val memoryDao: MemoryDao,
    private val syncQueueDao: SyncQueueDao,
    private val mapper: MemoryMapper,
    private val io: CoroutineDispatcher,
) : CollectionRepository {

    override fun observeAll(): Flow<List<Collection>> = collectionDao.observeAll().map { rows ->
        rows.map { mapper.toDomain(it) }
    }

    override suspend fun create(
        name: String,
        description: String,
        color: String,
        isPrivate: Boolean,
    ): Result<Collection> = withContext(io) {
        runCatching {
            val trimmed = name.trim()
            if (trimmed.length !in 1..120) throw AppFailure.InvalidInput("Give the collection a name.")
            val now = System.currentTimeMillis()
            val entity = CollectionEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                description = description.trim(),
                color = color,
                isPrivate = isPrivate,
                createdAt = now,
                updatedAt = now,
            )
            collectionDao.upsert(entity)
            syncQueueDao.enqueue(
                SyncQueueEntity(entityType = "collection", entityId = entity.id, operation = "upsert")
            )
            mapper.toDomain(entity)
        }
    }

    override suspend fun rename(id: String, name: String): Result<Unit> = withContext(io) {
        runCatching {
            val existing = collectionDao.findById(id)
                ?: throw AppFailure.InvalidInput("Collection not found.")
            collectionDao.upsert(
                existing.copy(name = name.trim(), updatedAt = System.currentTimeMillis(), pendingSync = true)
            )
            syncQueueDao.enqueue(
                SyncQueueEntity(entityType = "collection", entityId = id, operation = "upsert")
            )
            Unit
        }
    }

    override suspend fun delete(id: String) = withContext(io) {
        collectionDao.detachMemories(id)
        collectionDao.delete(id)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "collection", entityId = id, operation = "delete")
        )
    }

    override suspend fun addMemory(collectionId: String, memoryId: String) = withContext(io) {
        val memory = memoryDao.findById(memoryId) ?: return@withContext
        memoryDao.upsert(
            memory.copy(
                collectionId = collectionId,
                updatedAt = System.currentTimeMillis(),
                pendingSync = true,
                version = memory.version + 1,
            )
        )
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "memory", entityId = memoryId, operation = "upsert")
        )
    }
}

@Singleton
class TagRepositoryImpl @Inject constructor(
    private val tagDao: TagDao,
) : TagRepository {

    override fun observeTags(): Flow<List<Tag>> = tagDao.observeTagCounts().map { rows ->
        rows.map { Tag(name = it.label, count = it.total) }
    }

    override fun observeRecentTags(limit: Int): Flow<List<String>> = tagDao.observeRecentTags(limit)
}
