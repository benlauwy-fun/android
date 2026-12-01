package com.bitwarden.network.interceptor

import com.bitwarden.network.model.BaseUrlOverride
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * An [Interceptor] that optionally takes the current base URL of a request and replaces it with
 * the currently set base URL from the [baseUrlProvider], or with the base URL of a
 * [BaseUrlOverride] tag when the request has one.
 */
internal class BaseUrlInterceptor(
    private val baseUrlProvider: () -> String?,
) : Interceptor {

    private val baseHttpUrl: HttpUrl? get() = baseUrlProvider()?.toHttpUrlOrNull()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        val base = request
            .tag(BaseUrlOverride::class.java)
            ?.let { override ->
                override.baseUrl.toHttpUrlOrNull()
                    ?: throw IOException("Invalid base URL override: ${override.baseUrl}")
            }
            // If no base URL is set, we can simply skip
            ?: baseHttpUrl
            ?: return chain.proceed(request = request)

        // Update the base URL used.
        return chain.proceed(
            request = request
                .newBuilder()
                .url(url = request.url.replaceBaseUrlWith(baseUrl = base))
                .build(),
        )
    }
}

/**
 * Given a [HttpUrl], replaces the existing base URL with the given [baseUrl].
 */
private fun HttpUrl.replaceBaseUrlWith(
    baseUrl: HttpUrl,
) = baseUrl
    .newBuilder()
    .addEncodedPathSegments(
        this
            .encodedPathSegments
            .joinToString(separator = "/"),
    )
    .encodedQuery(this.encodedQuery)
    .build()
