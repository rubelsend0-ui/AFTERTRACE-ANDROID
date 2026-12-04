package com.aftertrace.app.data.remote

import com.aftertrace.app.core.util.UrlUtils
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Extracts title, description and preview image from a web page.
 *
 * Deliberately conservative: 12 second ceiling, 512 KB body cap, no cookies, no
 * JavaScript, no auth headers, and it identifies itself. Pages behind a paywall
 * or login simply yield nothing and the capture still succeeds with whatever the
 * user shared — authentication is never bypassed.
 */
@Singleton
class MetadataFetcher @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class PageMetadata(
        val title: String = "",
        val description: String = "",
        val imageUrl: String? = null,
        val siteName: String = "",
    )

    suspend fun fetch(rawUrl: String?): PageMetadata = withContext(Dispatchers.IO) {
        val url = UrlUtils.normalise(rawUrl) ?: return@withContext PageMetadata()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AFTERTRACE/1.0 (memory capture; +https://aftertrace.app)")
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                if (!response.isSuccessful || !contentType.contains("html", ignoreCase = true)) {
                    return@use PageMetadata()
                }
                val body = response.body?.source()?.let { source ->
                    source.request(MAX_BYTES)
                    source.buffer.snapshot().utf8()
                }.orEmpty()
                parse(body)
            }
        }.getOrDefault(PageMetadata())
    }

    private fun parse(html: String): PageMetadata {
        val head = html.substring(0, minOf(html.length, MAX_BYTES.toInt()))
        fun meta(name: String): String? {
            val patterns = listOf(
                Regex("""<meta[^>]+(?:property|name)=["']$name["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE),
                Regex("""<meta[^>]+content=["']([^"']*)["'][^>]+(?:property|name)=["']$name["']""", RegexOption.IGNORE_CASE),
            )
            return patterns.firstNotNullOfOrNull { pattern ->
                pattern.find(head)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            }
        }

        val title = meta("og:title")
            ?: Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE).find(head)
                ?.groupValues?.getOrNull(1)
            ?: ""
        return PageMetadata(
            title = decode(title).trim().take(300),
            description = decode(meta("og:description") ?: meta("description") ?: "").trim().take(1000),
            imageUrl = UrlUtils.normalise(meta("og:image")),
            siteName = meta("og:site_name").orEmpty(),
        )
    }

    private fun decode(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")

    private companion object {
        const val MAX_BYTES = 512_000L
    }
}
