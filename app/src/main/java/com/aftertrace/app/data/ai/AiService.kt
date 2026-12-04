package com.aftertrace.app.data.ai

import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.domain.model.Connection
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.model.MemoryInsight
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * The single entry point for AI work.
 *
 * Picks the configured provider, and on any provider failure (no network,
 * timeout, rate limit, bad key, malformed response) silently falls back to the
 * on-device engine. That is why no AI feature in the UI can dead-end.
 */
@Singleton
class AiService @Inject constructor(
    private val secureStore: SecureStore,
    json: Json,
) {
    private val json = json
    private val local = LocalAiProvider()

    @Volatile private var configuredBaseUrl: String = ""
    @Volatile private var configuredModel: String = ""

    fun configure(baseUrl: String, model: String) {
        configuredBaseUrl = baseUrl
        configuredModel = model
    }

    val activeProviderName: String
        get() = remoteOrNull()?.name ?: local.name

    val isRemote: Boolean get() = remoteOrNull() != null

    private fun remoteOrNull(): RemoteAiProvider? {
        val key = secureStore.aiApiKey?.takeIf { it.isNotBlank() } ?: return null
        val base = configuredBaseUrl.takeIf { it.isNotBlank() } ?: return null
        val model = configuredModel.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL
        return RemoteAiProvider(apiKey = key, baseUrl = base, model = model, json = json)
    }

    private inline fun <T> withFallback(remote: () -> Result<T>, fallback: () -> Result<T>): Result<T> =
        remote().recoverCatching { error ->
            if (error is CancellationException) throw error
            fallback().getOrThrow()
        }

    suspend fun summarize(text: String, maxWords: Int = 90): Result<String> =
        withFallback(
            remote = { remoteOrNull()?.summarize(text, maxWords) ?: Result.failure(NoProvider) },
            fallback = { local.summarize(text, maxWords) },
        )

    suspend fun categorise(title: String, text: String): Result<Pair<String, List<String>>> =
        withFallback(
            remote = { remoteOrNull()?.categorise(title, text) ?: Result.failure(NoProvider) },
            fallback = { local.categorise(title, text) },
        )

    suspend fun insights(title: String, text: String): Result<MemoryInsight> =
        withFallback(
            remote = { remoteOrNull()?.insights(title, text) ?: Result.failure(NoProvider) },
            fallback = { local.insights(title, text) },
        )

    suspend fun embed(text: String): List<Float> =
        runCatching { local.embed(text) }.getOrDefault(List(TextFeatures.VECTOR_DIM) { 0f })

    /** Ranks candidates against a query or an anchor memory. */
    suspend fun rank(query: String, documents: List<String>): List<Float> {
        val queryVector = embed(query)
        return documents.map { document -> TextFeatures.cosine(queryVector, embed(document)) }
    }

    suspend fun connections(anchor: Memory, candidates: List<Memory>, limit: Int): List<Connection> {
        if (candidates.isEmpty()) return emptyList()
        val anchorText = anchor.analysableText
        val scores = rank(anchorText, candidates.map { it.analysableText })
        val anchorTerms = TextFeatures.contentTerms(anchorText).toSet()
        return candidates.mapIndexed { index, candidate ->
            val shared = anchorTerms.intersect(TextFeatures.contentTerms(candidate.analysableText).toSet())
            Connection(
                memory = candidate,
                score = scores[index],
                sharedTerms = shared.take(5).toList(),
            )
        }
            .filter { it.score > 0.02f }
            .sortedByDescending { it.score }
            .take(limit)
    }

    /**
     * "Forgotten gems": old saves the user has probably forgotten. Ranked by how
     * much substance they contain and how long ago they were saved, so a rich
     * article beats an empty bookmark.
     */
    fun scoreForgotten(memory: Memory, now: Long = System.currentTimeMillis()): Float {
        val richness = (memory.analysableText.length / 4000f).coerceAtMost(1f)
        val ageDays = ((now - memory.createdAt) / 86_400_000f).coerceAtLeast(1f)
        val ageBonus = (ageDays / 365f).coerceAtMost(0.35f)
        val favouriteBonus = if (memory.isFavorite) 0.15f else 0f
        return richness * 0.6f + ageBonus + favouriteBonus
    }

    private object NoProvider : Exception("No remote AI provider configured")

    companion object {
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
    }
}
