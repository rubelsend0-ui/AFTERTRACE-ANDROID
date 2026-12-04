package com.aftertrace.app.data.repository

import com.aftertrace.app.data.ai.AiService
import com.aftertrace.app.data.ai.TextFeatures
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.RecentSearchDao
import com.aftertrace.app.data.local.entity.RecentSearchEntity
import com.aftertrace.app.data.local.entity.MemoryEntity
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.SearchHit
import com.aftertrace.app.domain.model.SearchQuery
import com.aftertrace.app.domain.repository.SearchRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Hybrid search that works with no network:
 *
 * 1. Room FTS4 narrows the candidate set (indexed, fast, prefix matching).
 * 2. A field-weighted score re-ranks them so a title match beats a body match.
 * 3. In semantic mode the query is embedded and candidates are ranked by cosine
 *    similarity, which catches "the AI business article" → "LLM pricing".
 *
 * Private memories never enter any of these paths.
 */
@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val memoryDao: MemoryDao,
    private val recentSearchDao: RecentSearchDao,
    private val aiService: AiService,
    private val mapper: MemoryMapper,
    private val io: CoroutineDispatcher,
) : SearchRepository {

    override fun observeRecentSearches(): Flow<List<String>> =
        recentSearchDao.observeRecent().map { rows -> rows.map { it.query } }

    override suspend fun search(query: SearchQuery): List<SearchHit> = withContext(io) {
        val candidates = candidateSet(query)
        if (candidates.isEmpty()) return@withContext emptyList()

        val text = query.text.trim()
        val hits = when {
            text.isEmpty() -> candidates.map { SearchHit(mapper.toDomain(it), 1f, "Filter match") }
            query.semantic -> semanticRank(text, candidates)
            else -> keywordRank(text, candidates)
        }
        hits.sortedWith(compareByDescending<SearchHit> { it.score }.thenByDescending { it.memory.createdAt })
    }

    private suspend fun candidateSet(query: SearchQuery): List<MemoryEntity> {
        val fts = if (query.text.isNotBlank() && !query.semantic) {
            memoryDao.searchFts(ftsExpression(query.text), limit = 120)
        } else {
            emptyList()
        }
        val base = if (fts.isNotEmpty()) fts else memoryDao.candidatesForSemanticSearch()
        return base.asSequence()
            .filter { entity ->
                (query.category == null || entity.category.equals(query.category, ignoreCase = true)) &&
                    (query.domain == null || entity.domain.equals(query.domain, ignoreCase = true)) &&
                    (query.contentType == null || entity.contentType == query.contentType.apiValue) &&
                    (query.from == null || entity.createdAt >= query.from) &&
                    (query.to == null || entity.createdAt <= query.to) &&
                    (query.tags.isEmpty() || query.tags.all { tag -> entity.tags.any { it.equals(tag, ignoreCase = true) } })
            }
            .toList()
    }

    /** Builds a safe FTS4 MATCH expression — every non-alphanumeric is stripped. */
    private fun ftsExpression(text: String): String =
        TextFeatures.contentTerms(text)
            .distinct()
            .take(8)
            .joinToString(" AND ") { "$it*" }
            .ifBlank { "\"$text\"" }

    private fun keywordRank(text: String, candidates: List<MemoryEntity>): List<SearchHit> {
        val terms = TextFeatures.contentTerms(text)
        if (terms.isEmpty()) return candidates.map { SearchHit(mapper.toDomain(it), 1f) }

        return candidates.mapNotNull { entity ->
            val memory = mapper.toDomain(entity)
            val fields = mapOf(
                "title" to (memory.title + " " + memory.tags.joinToString(" ")).lowercase() to 3.0f,
                "description" to memory.description.lowercase() to 1.4f,
                "content" to memory.contentText.lowercase() to 1.0f,
                "domain" to (memory.domain ?: "").lowercase() to 1.8f,
                "category" to memory.category.lowercase() to 1.2f,
            )
            var score = 0f
            val matched = mutableListOf<String>()
            for (term in terms) {
                val stemmed = TextFeatures.stem(term)
                val best = fields.values.maxOfOrNull { (value, weight) ->
                    if (value.contains(term) || value.contains(stemmed)) weight else 0f
                } ?: 0f
                if (best > 0f) {
                    score += best
                    matched += term
                }
            }
            if (matched.isEmpty()) return@mapNotNull null
            val coverage = matched.size.toFloat() / terms.size
            val phraseBonus = if (memory.title.lowercase().contains(text.lowercase())) 1.5f else 0f
            val recency = when {
                System.currentTimeMillis() - memory.createdAt <= 7 * 86_400_000L -> 0.2f
                System.currentTimeMillis() - memory.createdAt <= 30 * 86_400_000L -> 0.1f
                else -> 0f
            }
            SearchHit(
                memory = memory,
                score = score * coverage + phraseBonus + recency,
                reason = "Matched ${matched.take(4).joinToString(", ")}",
            )
        }
    }

    private suspend fun semanticRank(text: String, candidates: List<MemoryEntity>): List<SearchHit> {
        val memories = candidates.map(mapper::toDomain)
        val scores = aiService.rank(text, memories.map { it.analysableText })
        return memories.mapIndexedNotNull { index, memory ->
            val score = scores.getOrElse(index) { 0f }
            if (score <= 0.01f) null
            else SearchHit(memory = memory, score = score, reason = "Semantically similar")
        }
    }

    override suspend fun suggestions(prefix: String): List<String> = withContext(io) {
        val trimmed = prefix.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        memoryDao.candidatesForSemanticSearch()
            .asSequence()
            .map { it.title }
            .filter { it.contains(trimmed, ignoreCase = true) }
            .distinct()
            .take(8)
            .toList()
    }

    override suspend fun rememberSearch(text: String, semantic: Boolean) = withContext(io) {
        val trimmed = text.trim().take(200)
        if (trimmed.length < 2) return@withContext
        recentSearchDao.remember(
            RecentSearchEntity(query = trimmed, mode = if (semantic) "semantic" else "keyword")
        )
        recentSearchDao.trim()
    }

    override suspend fun clearHistory() = withContext(io) { recentSearchDao.clear() }
}
