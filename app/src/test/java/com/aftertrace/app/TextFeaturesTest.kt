package com.aftertrace.app

import com.aftertrace.app.data.ai.TextFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFeaturesTest {

    @Test
    fun `stopwords and short tokens are dropped`() {
        val terms = TextFeatures.contentTerms("The a of an cat dog")
        assertTrue(terms.contains("cat"))
        assertTrue(terms.contains("dog"))
        assertTrue(terms.none { it == "the" || it == "of" })
    }

    @Test
    fun `plurals and gerunds stem together`() {
        assertEquals(TextFeatures.stem("startups"), TextFeatures.stem("startup"))
        assertEquals(TextFeatures.stem("designing"), TextFeatures.stem("design"))
        assertEquals(TextFeatures.stem("papers"), TextFeatures.stem("paper"))
    }

    @Test
    fun `artificial intelligence folds to ai`() {
        assertTrue(TextFeatures.contentTerms("artificial intelligence startups").contains("ai"))
    }

    @Test
    fun `cosine is bounded and symmetric`() {
        val a = TextFeatures.vector("kotlin coroutines structured concurrency")
        val b = TextFeatures.vector("kotlin coroutines make async readable")
        val ab = TextFeatures.cosine(a, b)
        val ba = TextFeatures.cosine(b, a)
        assertEquals(ab, ba, 0.0001f)
        assertTrue(ab in 0f..1f)
        assertTrue(ab > 0f)
    }

    @Test
    fun `unrelated texts score lower than related ones`() {
        val query = TextFeatures.vector("kotlin coroutines")
        val related = TextFeatures.vector("coroutines in kotlin suspend functions")
        val unrelated = TextFeatures.vector("tomato basil pasta recipe")
        assertTrue(TextFeatures.cosine(query, related) > TextFeatures.cosine(query, unrelated))
    }

    @Test
    fun `vectors are normalised and deterministic`() {
        val first = TextFeatures.vector("vector similarity search")
        val second = TextFeatures.vector("vector similarity search")
        assertEquals(first, second)
        val norm = kotlin.math.sqrt(first.sumOf { (it * it).toDouble() }).toFloat()
        assertTrue(norm in 0.99f..1.01f)
    }
}
