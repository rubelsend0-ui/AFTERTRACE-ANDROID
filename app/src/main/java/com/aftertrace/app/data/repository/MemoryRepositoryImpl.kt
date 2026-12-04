package com.aftertrace.app.data.repository

import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.core.util.UrlUtils
import com.aftertrace.app.data.ai.AiService
import com.aftertrace.app.data.local.dao.CollectionDao
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.local.dao.TagDao
import com.aftertrace.app.data.local.entity.MemoryEntity
import com.aftertrace.app.data.local.entity.SyncQueueEntity
import com.aftertrace.app.data.prefs.UserPreferences
import com.aftertrace.app.data.remote.MetadataFetcher
import com.aftertrace.app.domain.model.Connection
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.model.MemoryInsight
import com.aftertrace.app.domain.repository.MemoryRepository
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class MemoryRepositoryImpl @Inject constructor(
    private val memoryDao: MemoryDao,
    private val tagDao: TagDao,
    private val collectionDao: CollectionDao,
    private val syncQueueDao: SyncQueueDao,
    private val mapper: MemoryMapper,
    private val aiService: AiService,
    private val metadataFetcher: MetadataFetcher,
    private val preferences: UserPreferences,
    private val io: CoroutineDispatcher,
) : MemoryRepository {

    override fun observeRecent(limit: Int): Flow<List<Memory>> =
        memoryDao.observeRecent(limit).map { rows -> rows.map(mapper::toDomain) }

    override fun observeFavourites(): Flow<List<Memory>> =
        memoryDao.observeFavourites().map { rows -> rows.map(mapper::toDomain) }

    override fun observePrivate(): Flow<List<Memory>> =
        memoryDao.observePrivate().map { rows -> rows.map(mapper::toDomain) }

    override fun observeInCollection(collectionId: String): Flow<List<Memory>> =
        memoryDao.observeInCollection(collectionId).map { rows -> rows.map(mapper::toDomain) }

    override fun observeTotal(): Flow<Int> = memoryDao.observeTotal()

    override fun observeCategoryCounts(): Flow<List<Pair<String, Int>>> =
        memoryDao.observeCategoryCounts().map { rows -> rows.map { it.label to it.total } }

    override fun observeDomainCounts(): Flow<List<Pair<String, Int>>> =
        memoryDao.observeDomainCounts().map { rows -> rows.map { it.label to it.total } }

    override fun observeTypeCounts(): Flow<List<Pair<String, Int>>> =
        memoryDao.observeTypeCounts().map { rows -> rows.map { it.label to it.total } }

    override suspend fun get(id: String): Memory? = withContext(io) {
        memoryDao.findById(id)?.let(mapper::toDomain)
    }

    override suspend fun capture(draft: MemoryDraft): Result<Memory> = withContext(io) {
        runCatching {
            val settings = preferences.settings.first()
            val url = UrlUtils.normalise(draft.url)
            val text = draft.contentText.trim()
            val title = draft.title.trim()

            if (url == null && text.isEmpty() && title.isEmpty() && draft.localUri == null) {
                throw AppFailure.InvalidInput("Add a link, some text or a file first.")
            }

            // Metadata is fetched only when the user did not supply a title.
            var resolvedTitle = title
            var resolvedDescription = draft.description
            var preview = draft.previewImageUrl
            if (url != null && resolvedTitle.isEmpty()) {
                val metadata = runCatching { metadataFetcher.fetch(url) }.getOrNull()
                if (metadata != null) {
                    resolvedTitle = metadata.title
                    if (resolvedDescription.isBlank()) resolvedDescription = metadata.description
                    if (preview.isNullOrBlank()) preview = metadata.imageUrl
                }
            }

            val hash = MemoryMapper.contentHash(url, resolvedTitle, text)
            memoryDao.findByContentHash(hash)?.let { existing ->
                throw AppFailure.Duplicate(existing.id)
            }

            val contentType = if (draft.contentType != ContentType.LINK) {
                draft.contentType
            } else {
                ContentType.infer(url, draft.localUri != null, draft.localUri?.contains("image") == true)
            }

            val now = System.currentTimeMillis()
            var memory = Memory(
                id = UUID.randomUUID().toString(),
                clientId = UUID.randomUUID().toString(),
                title = resolvedTitle,
                description = resolvedDescription,
                url = url,
                domain = UrlUtils.domainOf(url),
                contentType = contentType,
                previewImageUrl = preview,
                contentText = text,
                category = draft.category,
                tags = draft.tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct(),
                collectionId = draft.collectionId,
                isPrivate = draft.isPrivate,
                localUri = draft.localUri,
                createdAt = now,
                updatedAt = now,
            )

            if (settings.aiCategorisation || settings.aiSummaries) {
                memory = enrich(memory, settings.aiCategorisation, settings.aiSummaries)
            }

            memoryDao.upsert(mapper.toEntity(memory))
            tagDao.syncLinks(memory.id, memory.tags)
            enqueueUpsert(memory.id)
            mapper.toDomain(memoryDao.findById(memory.id) ?: mapper.toEntity(memory))
        }.recoverCatching { failure ->
            throw when (failure) {
                is AppFailure -> failure
                is IOException -> AppFailure.Network()
                else -> failure
            }
        }
    }

    /** Runs the AI pass and merges whatever it produced into the memory. */
    private suspend fun enrich(memory: Memory, categorise: Boolean, summarise: Boolean): Memory {
        val insight = aiService.insights(memory.title, memory.analysableText).getOrNull() ?: return memory
        return memory.copy(
            category = if (categorise && insight.category != "Uncategorised") insight.category else memory.category,
            summary = if (summarise) insight.summary else memory.summary,
            tags = (memory.tags + if (categorise) insight.tags else emptyList()).distinct().take(8),
        )
    }

    override suspend fun update(memory: Memory): Result<Unit> = withContext(io) {
        runCatching {
            val existing = memoryDao.findById(memory.id)
                ?: throw AppFailure.InvalidInput("That memory no longer exists.")
            val updated = memory.copy(updatedAt = System.currentTimeMillis(), version = existing.version + 1)
            memoryDao.upsert(mapper.toEntity(updated))
            tagDao.syncLinks(updated.id, updated.tags)
            enqueueUpsert(updated.id)
            Unit
        }
    }

    override suspend fun setFavourite(id: String, favourite: Boolean) = withContext(io) {
        memoryDao.setFavourite(id, favourite)
        enqueueUpsert(id)
    }

    override suspend fun delete(id: String) = withContext(io) {
        memoryDao.softDelete(id)
        enqueueUpsert(id)
    }

    override suspend fun restore(id: String) = withContext(io) {
        memoryDao.restore(id)
        enqueueUpsert(id)
    }

    override suspend fun timelinePage(before: Long, limit: Int): List<Memory> = withContext(io) {
        memoryDao.timelinePage(before, limit).map(mapper::toDomain)
    }

    override suspend fun forgottenGems(olderThanDays: Long, limit: Int): List<Memory> = withContext(io) {
        val cutoff = System.currentTimeMillis() - olderThanDays * 86_400_000L
        memoryDao.olderThan(cutoff, 200)
            .map(mapper::toDomain)
            .sortedByDescending { aiService.scoreForgotten(it) }
            .take(limit)
    }

    override suspend fun connections(forId: String, limit: Int): List<Connection> = withContext(io) {
        val anchor = memoryDao.findById(forId)?.let(mapper::toDomain) ?: return@withContext emptyList()
        val candidates = memoryDao.candidatesForSemanticSearch()
            .filter { it.id != forId }
            .filter { !it.isPrivate || anchor.isPrivate }
            .map(mapper::toDomain)
        aiService.connections(anchor, candidates, limit)
    }

    override suspend fun insightsFor(id: String): Result<MemoryInsight> = withContext(io) {
        runCatching {
            val memory = memoryDao.findById(id)?.let(mapper::toDomain)
                ?: throw AppFailure.InvalidInput("That memory no longer exists.")
            val insight = aiService.insights(memory.title, memory.analysableText).getOrThrow()
            val merged = memory.copy(
                summary = insight.summary.ifBlank { memory.summary },
                category = insight.category.takeIf { it != "Uncategorised" } ?: memory.category,
                tags = (memory.tags + insight.tags).distinct().take(8),
                updatedAt = System.currentTimeMillis(),
            )
            memoryDao.upsert(mapper.toEntity(merged))
            tagDao.syncLinks(merged.id, merged.tags)
            enqueueUpsert(merged.id)
            insight
        }
    }

    override suspend fun refreshMetadata(id: String): Result<Unit> = withContext(io) {
        runCatching {
            val memory = memoryDao.findById(id)?.let(mapper::toDomain)
                ?: throw AppFailure.InvalidInput("That memory no longer exists.")
            val url = memory.url ?: throw AppFailure.InvalidInput("This memory has no link to refresh.")
            val metadata = metadataFetcher.fetch(url)
            if (metadata.title.isBlank() && metadata.description.isBlank()) {
                throw AppFailure.InvalidInput("That page did not allow previews.")
            }
            val merged = memory.copy(
                title = memory.title.ifBlank { metadata.title },
                description = memory.description.ifBlank { metadata.description },
                previewImageUrl = memory.previewImageUrl ?: metadata.imageUrl,
                updatedAt = System.currentTimeMillis(),
            )
            memoryDao.upsert(mapper.toEntity(merged))
            enqueueUpsert(merged.id)
            Unit
        }
    }

    private suspend fun enqueueUpsert(memoryId: String) {
        syncQueueDao.enqueue(
            SyncQueueEntity(
                entityType = "memory",
                entityId = memoryId,
                operation = "upsert",
            )
        )
    }
}
