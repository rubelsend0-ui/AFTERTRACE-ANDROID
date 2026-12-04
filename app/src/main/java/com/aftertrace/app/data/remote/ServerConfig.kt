package com.aftertrace.app.data.remote

/**
 * The API host is user-configurable (self-hosting is a first-class feature), so
 * Retrofit cannot bake it in at construction time. Every request passes through
 * [BaseUrlInterceptor], which rewrites the placeholder host with the value the
 * user configured.
 */
object ServerConfig {

    const val PLACEHOLDER = "https://api.aftertrace.invalid/"
    const val DEFAULT_BASE_URL = "https://aftertrace-api.onrender.com/"

    @Volatile
    var baseUrl: String = DEFAULT_BASE_URL

    fun apiBase(): String = normalise(baseUrl)

    fun normalise(raw: String?): String {
        val trimmed = raw?.trim().orEmpty().ifEmpty { DEFAULT_BASE_URL }
        val withScheme = when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            else -> "https://$trimmed"
        }
        return if (withScheme.endsWith('/')) withScheme else "$withScheme/"
    }

    fun isLocal(base: String = baseUrl): Boolean {
        val host = runCatching { java.net.URI(normalise(base)).host }.getOrNull() ?: return false
        return host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1"
    }
}
