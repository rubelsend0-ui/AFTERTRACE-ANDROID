package com.aftertrace.app.data.ai

import com.aftertrace.app.domain.model.MemoryInsight

/**
 * The seam between the app and whatever model is doing the thinking.
 *
 * Two implementations ship: [LocalAiProvider], which runs entirely on the device
 * and needs no key, and [RemoteAiProvider], which speaks the OpenAI-compatible
 * chat API so any provider (OpenAI, Groq, Together, a self-hosted vLLM) works.
 * Callers never see which one answered; [AiService] guarantees a result.
 */
interface AiProvider {
    val name: String

    suspend fun summarize(text: String, maxWords: Int = 90): Result<String>

    suspend fun categorise(title: String, text: String): Result<Pair<String, List<String>>>

    suspend fun insights(title: String, text: String): Result<MemoryInsight>

    suspend fun embed(text: String): List<Float>

    fun similarity(a: List<Float>, b: List<Float>): Float
}
