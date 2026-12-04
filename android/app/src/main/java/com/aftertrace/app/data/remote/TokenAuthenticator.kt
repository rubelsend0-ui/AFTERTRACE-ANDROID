package com.aftertrace.app.data.remote

import com.aftertrace.app.data.security.SecureStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

/**
 * Silent access-token refresh.
 *
 * A single refresh happens at a time (guarded by a lock) and the retried request
 * re-reads the token from storage, so parallel 401s do not each rotate the
 * refresh token and trigger the server's replay protection.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val secureStore: SecureStore,
) : Authenticator {

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header("X-Retry-After-Refresh") != null) return null
        if (response.request.url.encodedPath.endsWith("/auth/refresh")) return null

        val staleToken = secureStore.accessToken
        synchronized(lock) {
            val current = secureStore.accessToken
            // Another thread already refreshed while this one waited.
            if (current != null && current != staleToken) return retry(response, current)
            if (!refreshBlocking()) return null
            val fresh = secureStore.accessToken ?: return null
            return retry(response, fresh)
        }
    }

    private fun retry(response: Response, token: String): Request =
        response.request.newBuilder()
            .header("Authorization", "Bearer $token")
            .header("X-Retry-After-Refresh", "1")
            .build()

    private fun refreshBlocking(): Boolean = runBlocking {
        val refreshToken = secureStore.refreshToken ?: return@runBlocking false
        val body = """{"refresh_token":"$refreshToken"}"""
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(ServerConfig.apiBase() + "api/v1/auth/refresh")
            .post(body)
            .build()
        val client = OkHttpClient.Builder().build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val payload = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                val access = payload["access_token"]?.jsonPrimitive?.content ?: return@use false
                val refresh = payload["refresh_token"]?.jsonPrimitive?.content
                val expiresAt = payload["expires_at"]?.jsonPrimitive?.content
                secureStore.saveTokens(access, refresh, expiresAt)
                true
            }
        }.getOrDefault(false)
    }
}
