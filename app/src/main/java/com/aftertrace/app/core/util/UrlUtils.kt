package com.aftertrace.app.core.util

import java.net.URI
import java.net.URISyntaxException

/**
 * URL normalisation and classification. Everything that arrives from the
 * Sharesheet is untrusted, so every value passes through here before it is
 * stored or opened.
 */
object UrlUtils {

    private val TRACKING_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "igshid", "ref", "ref_src", "si",
    )

    private val VIDEO_HOSTS = setOf("youtube.com", "youtu.be", "m.youtube.com", "vimeo.com")
    private val SOCIAL_HOSTS = setOf(
        "x.com", "twitter.com", "instagram.com", "linkedin.com", "reddit.com",
        "threads.net", "facebook.com", "mastodon.social", "bsky.app",
    )

    /** Returns a cleaned absolute http(s) URL, or null when the input is unsafe. */
    fun normalise(raw: String?): String? {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return null
        val withScheme = if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
            candidate
        } else if (candidate.contains("://")) {
            return null // javascript:, file:, content:, intent: — never allowed
        } else {
            "https://$candidate"
        }
        return try {
            val uri = URI(withScheme)
            val host = uri.host?.lowercase() ?: return null
            if (!host.contains('.') && host != "localhost") return null
            val scheme = uri.scheme.lowercase()
            if (scheme != "http" && scheme != "https") return null
            URI(scheme, uri.userInfo, host, uri.port, uri.path, stripTracking(uri.rawQuery), uri.fragment)
                .toString()
        } catch (_: URISyntaxException) {
            null
        }
    }

    private fun stripTracking(query: String?): String? {
        if (query.isNullOrBlank()) return null
        val kept = query.split('&').filterNot { pair ->
            TRACKING_PARAMS.contains(pair.substringBefore('=').lowercase())
        }
        return kept.takeIf { it.isNotEmpty() }?.joinToString("&")
    }

    fun domainOf(url: String?): String? = normalise(url)?.let { safe ->
        runCatching { URI(safe).host?.lowercase() }.getOrNull()
    }?.removePrefix("www.")

    fun firstUrlIn(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = Regex("""https?://\S+""").find(text) ?: return null
        return normalise(match.value.trimEnd('.', ',', ')', '"', '\''))
    }

    fun isVideo(url: String?): Boolean = domainOf(url)?.let { VIDEO_HOSTS.contains(it) } == true

    fun isSocial(url: String?): Boolean = domainOf(url)?.let { SOCIAL_HOSTS.contains(it) } == true

    fun isPdf(url: String?): Boolean = url?.substringBefore('?')?.lowercase()?.endsWith(".pdf") == true

    /** Label shown under a card: domain, or the content type for notes. */
    fun displayHost(url: String?): String? = domainOf(url)
}
