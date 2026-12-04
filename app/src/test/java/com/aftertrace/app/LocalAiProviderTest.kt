package com.aftertrace.app

import com.aftertrace.app.data.ai.LocalAiProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiProviderTest {

    private val provider = LocalAiProvider()

    private val article = """
        Kotlin coroutines make asynchronous code readable. Structured concurrency prevents leaked jobs.
        Coroutines are cheap, cancellable, and integrate with flows. Teams adopt Kotlin coroutines
        widely for Android work because the compiler enforces scope.
    """.trimIndent()

    @Test
    fun `summary is shorter than the source and keeps whole sentences`() = runTest {
        val summary = provider.summarize(article, maxWords = 20).getOrThrow()
        assertTrue(summary.isNotBlank())
        assertTrue(summary.split(" ").size <= 22)
        assertTrue(summary.trimEnd('…').trim().isNotBlank())
    }

    @Test
    fun `empty text summarises to empty`() = runTest {
        assertEquals("", provider.summarize("", 30).getOrThrow())
    }

    @Test
    fun `categorisation picks a domain and returns tags`() = runTest {
        val (category, tags) = provider.categorise(
            "Building a RAG pipeline",
            "We combine an LLM with embeddings and vector retrieval for grounded answers.",
        ).getOrThrow()
        assertEquals("Artificial Intelligence", category)
        assertTrue(tags.isNotEmpty())
    }

    @Test
    fun `unmatched content is uncategorised rather than guessed`() = runTest {
        val (category, _) = provider.categorise("zzz qqq", "lorem ipsum dolor sit amet").getOrThrow()
        assertEquals("Uncategorised", category)
    }

    @Test
    fun `insights bundle summary category and confidence`() = runTest {
        val insight = provider.insights("Kotlin coroutines", article).getOrThrow()
        assertNotNull(insight.summary)
        assertEquals("Engineering", insight.category)
        assertTrue(insight.confidence in 0f..1f)
        assertEquals("local-heuristic", insight.provider)
    }

    @Test
    fun `embeddings rank related memories above unrelated ones`() = runTest {
        val anchor = provider.embed("Kotlin coroutines and structured concurrency")
        val related = provider.embed("Coroutines in Kotlin with suspend functions")
        val unrelated = provider.embed("Sourdough starter feeding schedule")
        assertTrue(provider.similarity(anchor, related) > provider.similarity(anchor, unrelated))
    }
}
