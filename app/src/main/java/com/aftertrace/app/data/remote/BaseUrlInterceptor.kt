package com.aftertrace.app.data.remote

import java.io.IOException
import javax.inject.Inject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/** Rewrites the placeholder host with the server the user configured. */
class BaseUrlInterceptor @Inject constructor() : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val base = ServerConfig.apiBase().toHttpUrlOrNull()
            ?: throw IOException("Invalid server address")
        val target = request.url
        val rewritten = target.newBuilder()
            .scheme(base.scheme)
            .host(base.host)
            .port(base.port)
            .build()
        return chain.proceed(request.newBuilder().url(rewritten).build())
    }
}
