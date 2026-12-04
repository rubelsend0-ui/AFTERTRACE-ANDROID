package com.aftertrace.app.data.remote

import com.aftertrace.app.data.security.SecureStore
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Attaches the bearer token to authenticated calls.
 *
 * Deliberately skips the auth endpoints: sending an expired token to /refresh
 * would trigger the authenticator and loop.
 */
@Singleton
class AuthInterceptor @Inject constructor(private val secureStore: SecureStore) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        val isAuthEndpoint = path.endsWith("/auth/login") ||
            path.endsWith("/auth/register") ||
            path.endsWith("/auth/refresh")

        if (isAuthEndpoint) return chain.proceed(request)

        val token = secureStore.accessToken
        if (token.isNullOrBlank()) return chain.proceed(request)

        return chain.proceed(
            request.newBuilder()
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()
        )
    }
}
