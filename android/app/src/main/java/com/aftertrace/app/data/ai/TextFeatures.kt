package com.aftertrace.app.data.ai

import kotlin.math.sqrt

/**
 * Text utilities shared by the local provider and the search engine.
 *
 * The vector is a deterministic hashed bag-of-words (FNV-1a, 256 buckets),
 * L2-normalised so cosine similarity is a plain dot product. It is not a neural
 * embedding, but it makes semantic-ish retrieval work with zero network calls
 * and zero model downloads, which is what offline-first requires.
 */
object TextFeatures {

    const val VECTOR_DIM = 256

    val STOPWORDS = setOf(
        "the", "a", "an", "and", "or", "but", "if", "then", "than", "that", "this", "these", "those",
        "of", "to", "in", "on", "for", "with", "as", "at", "by", "from", "is", "are", "was", "were",
        "be", "been", "being", "it", "its", "i", "you", "we", "they", "he", "she", "his", "her",
        "their", "our", "my", "me", "not", "no", "do", "does", "did", "have", "has", "had", "will",
        "would", "can", "could", "should", "about", "into", "over", "after", "before", "so", "such",
        "very", "just", "also", "how", "what", "which", "who", "when", "where", "why",
    )

    private val SYNONYMS = mapOf(
        "artificial" to "ai", "intelligence" to "ai", "ml" to "ai", "llm" to "ai", "gpt" to "ai",
        "startups" to "startup", "companies" to "company", "websites" to "website",
        "articles" to "article", "papers" to "paper", "videos" to "video", "documents" to "document",
        "javascript" to "js", "designing" to "design", "designed" to "design",
    )

    private val WORD = Regex("[a-zA-Z][a-zA-Z0-9'\\-]{1,}")

    fun tokenize(text: String): List<String> =
        WORD.findAll(text.lowercase()).map { it.value }.toList()

    /** Light stemming: plurals and gerunds are where bag-of-words retrieval fails. */
    fun stem(term: String): String {
        if (term.length <= 4) return term
        val suffixes = listOf("ies" to "y", "sses" to "ss", "ing" to "", "edly" to "", "ed" to "", "es" to "", "s" to "")
        for ((suffix, replacement) in suffixes) {
            if (term.endsWith(suffix) && term.length - suffix.length >= 3) {
                return term.dropLast(suffix.length) + replacement
            }
        }
        return term
    }

    fun contentTerms(text: String): List<String> {
        val folded = text.lowercase()
            .replace("artificial intelligence", "ai")
            .replace("machine learning", "ai")
        return tokenize(folded)
            .filter { it !in STOPWORDS && it.length > 2 }
            .map { SYNONYMS[it] ?: it }
            .map { stem(it) }
    }

    fun vector(text: String): List<Float> {
        val buckets = FloatArray(VECTOR_DIM)
        for (term in contentTerms(text)) {
            buckets[fnv(term) % VECTOR_DIM] += 1f
        }
        val norm = sqrt(buckets.sumOf { (it * it).toDouble() }).toFloat()
        if (norm <= 0f) return buckets.toList()
        return buckets.map { it / norm }
    }

    fun cosine(a: List<Float>, b: List<Float>): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0f
        for (index in a.indices) dot += a[index] * b[index]
        return dot.coerceIn(0f, 1f)
    }

    private fun fnv(term: String): Int {
        var hash = -2128831035 // 2166136261 as a signed Int
        for (byte in term.toByteArray(Charsets.UTF_8)) {
            hash = hash xor byte.toInt()
            hash *= 16777619
        }
        return hash and 0x7fffffff
    }

    fun sentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
