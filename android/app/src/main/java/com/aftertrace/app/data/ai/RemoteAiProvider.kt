package com.aftertrace.app.data.ai

import com.aftertrace.app.domain.model.MemoryInsight
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OpenAI-compatible chat provider.
 *
 * Works against OpenAI, Groq, Together, OpenRouter or a self-hosted vLLM/ollama
 * gateway — anything that implements `POST /chat/completions`. The key is read
 * from encrypted storage at call time and never logged.
 *
 * Failure handling is explicit: network errors and 5xx/429 are retried with
 * exponential backoff, then the exception propagates so [AiService] can fall
 * back to the local engine instead of showing an error to the user.
 */
class RemoteAiProvider(
    private val apiKey: String,
    private val baseUrl: String,
    private val model: String,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : AiProvider {

    override val name: String = "remote:$model"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun summarize(text: String, maxWords: Int): Result<String> = runCatching {
        val raw = chat(
            system = "You summarise saved web content. Reply with JSON only: " +
                "{\"summary\": string, \"keywords\": string[]}. Keep the summary under $maxWords words.",
            user = text,
        )
        val parsed = parseJsonObject(raw)
        parsed["summary"]?.jsonPrimitive?.content?.trim().orEmpty()
    }.mapCatching { if (it.isBlank()) error("empty summary") }

    override suspend fun categorise(title: String, text: String): Result<Pair<String, List<String>>> =
        runCatching {
            val taxonomy = LocalAiProvider.CATEGORY_RULES.keys.joinToString(", ") + ", Uncategorised"
            val raw = chat(
                system = "Classify the saved item. Reply with JSON only: " +
                    "{\"category\": string, \"confidence\": number, \"tags\": string[]}. " +
                    "Choose exactly one category from: $taxonomy.",
                user = "Title: $title\n\nContent:\n${text.take(8000)}",
            )
            val parsed = parseJsonObject(raw)
            val category = parsed["category"]?.jsonPrimitive?.content
                ?.takeIf { it in LocalAiProvider.CATEGORY_RULES.keys || it == "Uncategorised" }
                ?: "Uncategorised"
            val tags = parsed["tags"]?.jsonArray?.mapNotNull {
                runCatching { it.jsonPrimitive.content.lowercase() }.getOrNull()
            }?.take(8).orEmpty()
            category to tags
        }

    override suspend fun insights(title: String, text: String): Result<MemoryInsight> = runCatching {
        val (category, tags) = categorise(title, text).getOrThrow()
        val summary = summarize(text, 80).getOrThrow()
        MemoryInsight(
            summary = summary,
            category = category,
            tags = tags,
            confidence = 0.8f,
            provider = name,
        )
    }

    /** Chat providers do not always expose embeddings; the local vector is used. */
    override suspend fun embed(text: String): List<Float> = TextFeatures.vector(text)

    override fun similarity(a: List<Float>, b: List<Float>): Float = TextFeatures.cosine(a, b)

    private suspend fun chat(system: String, user: String): String = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", system)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", user.take(12_000))
                })
            })
        }
        val endpoint = baseUrl.trimEnd('/') + "/chat/completions"
        var delayMillis = 500L
        var lastError: Throwable? = null

        repeat(3) { attempt ->
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when {
                        response.isSuccessful -> {
                            val content = json.parseToJsonElement(body)
                                .jsonObject["choices"]?.jsonArray
                                ?.firstOrNull()?.jsonObject
                                ?.get("message")?.jsonObject
                                ?.get("content")?.jsonPrimitive?.content
                                ?: error("Malformed provider response")
                            return@withContext content
                        }
                        response.code == 429 || response.code >= 500 -> {
                            lastError = IllegalStateException("Provider unavailable (${response.code})")
                            val retryAfter = response.header("Retry-After")?.toLongOrNull()?.times(1000)
                                ?: delayMillis
                            delay(retryAfter.coerceAtMost(5_000L))
                        }
                        else -> error("Provider rejected the request (${response.code})")
                    }
                }
            } catch (io: java.io.IOException) {
                lastError = io
                delay(delayMillis)
            }
            delayMillis *= 2
        }
        throw lastError ?: IllegalStateException("Provider unavailable")
    }

    private fun parseJsonObject(raw: String): JsonObject {
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        runCatching { json.parseToJsonElement(cleaned).jsonObject }.getOrNull()?.let { return it }
        val match = Regex("\\{.*}", RegexOption.DOT_MATCHES_ALL).find(cleaned)
            ?: error("Provider did not return JSON")
        return json.parseToJsonElement(match.value).jsonObject
    }

    private companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
