package com.aftertrace.app.data.ai

import com.aftertrace.app.domain.model.MemoryInsight

/**
 * On-device AI: extractive summarisation, keyword scoring and rule-based
 * categorisation. No network, no model download, no API key, and it never leaves
 * the device — which is why it is also the privacy default.
 */
class LocalAiProvider : AiProvider {

    override val name: String = "local-heuristic"

    override suspend fun summarize(text: String, maxWords: Int): Result<String> = runCatching {
        val sentences = TextFeatures.sentences(text)
        if (sentences.isEmpty()) return@runCatching ""

        val frequencies = TextFeatures.contentTerms(text).groupingBy { it }.eachCount()
        if (frequencies.isEmpty()) return@runCatching sentences.joinToString(" ").take(600)

        val peak = frequencies.values.max().toFloat()
        val scored = sentences.take(120).mapIndexedNotNull { index, sentence ->
            val terms = TextFeatures.contentTerms(sentence)
            if (terms.isEmpty()) return@mapIndexedNotNull null
            val density = terms.sumOf { frequencies[it] ?: 0 }.toFloat() / (terms.size * peak)
            val positionBonus = when {
                index == 0 -> 1.0f
                index < 3 -> 0.25f
                else -> 0f
            }
            val lengthPenalty = if (terms.size < 4) 0.7f else 1f
            Triple(density * lengthPenalty + positionBonus, index, sentence)
        }.sortedByDescending { it.first }

        val chosen = mutableListOf<Pair<Int, String>>()
        var budget = maxWords
        for ((_, index, sentence) in scored) {
            val words = sentence.split(' ').size
            if (words > budget && chosen.isNotEmpty()) continue
            chosen += index to sentence
            budget -= words
            if (budget <= 8) break
        }
        val summary = chosen.sortedBy { it.first }.joinToString(" ") { it.second }
        if (summary.split(' ').size > maxWords) {
            summary.split(' ').take(maxWords).joinToString(" ") + "…"
        } else {
            summary
        }
    }

    override suspend fun categorise(title: String, text: String): Result<Pair<String, List<String>>> =
        runCatching {
            val haystack = "$title $title ${text.take(4000)}".lowercase()
            val best = CATEGORY_RULES.maxByOrNull { (_, needles) -> needles.sumOf { countOf(haystack, it) } }
            val hits = best?.value?.sumOf { countOf(haystack, it) } ?: 0
            val category = if (hits > 0) best!!.key else "Uncategorised"
            val frequencies = TextFeatures.contentTerms(haystack).groupingBy { it }.eachCount()
            val tags = frequencies.entries.sortedByDescending { it.value }.take(5).map { it.key }
            category to tags
        }

    override suspend fun insights(title: String, text: String): Result<MemoryInsight> = runCatching {
        val (category, tags) = categorise(title, text).getOrThrow()
        val summary = summarize(text, 80).getOrThrow()
        val haystack = "$title ${text.take(4000)}".lowercase()
        val hits = CATEGORY_RULES[category]?.sumOf { countOf(haystack, it) } ?: 0
        val confidence = if (hits == 0) 0.15f else (0.35f + hits / (hits + 6f)).coerceAtMost(0.95f)
        MemoryInsight(
            summary = summary,
            category = category,
            tags = tags,
            confidence = confidence,
            provider = name,
        )
    }

    override suspend fun embed(text: String): List<Float> = TextFeatures.vector(text)

    override fun similarity(a: List<Float>, b: List<Float>): Float = TextFeatures.cosine(a, b)

    private fun countOf(haystack: String, needle: String): Int {
        var index = haystack.indexOf(needle)
        var count = 0
        while (index >= 0) {
            count++
            index = haystack.indexOf(needle, index + needle.length)
        }
        return count
    }

    companion object {
        /** The taxonomy shown in Discover; kept small on purpose so it stays useful. */
        val CATEGORY_RULES: Map<String, List<String>> = mapOf(
            "Artificial Intelligence" to listOf("ai", "llm", "gpt", "neural", "machine learning", "transformer", "embedding", "prompt", "inference", "agent", "rag", "model"),
            "Engineering" to listOf("api", "kotlin", "python", "database", "kubernetes", "docker", "architecture", "backend", "frontend", "compiler", "latency", "cache", "distributed", "sql"),
            "Design" to listOf("design", "typography", "figma", "ux", "ui", "layout", "colour", "color", "prototype", "animation", "brand", "grid"),
            "Business" to listOf("revenue", "startup", "market", "funding", "growth", "pricing", "customer", "strategy", "profit", "investor", "saas", "churn"),
            "Science" to listOf("research", "study", "physics", "biology", "climate", "quantum", "experiment", "paper", "hypothesis", "space", "isro", "nasa"),
            "Health" to listOf("health", "fitness", "sleep", "nutrition", "workout", "mental", "medical", "doctor", "diet", "exercise"),
            "Finance" to listOf("stock", "invest", "mutual fund", "tax", "budget", "savings", "portfolio", "nifty", "sensex", "crypto", "interest rate"),
            "Learning" to listOf("tutorial", "course", "guide", "learn", "lesson", "explained", "documentation", "cheatsheet", "roadmap", "notes"),
            "Entertainment" to listOf("movie", "film", "series", "music", "album", "trailer", "game", "podcast", "book", "review"),
        )
    }
}
