package com.bitwarden.network.model

/**
 * A request tag that makes the [com.bitwarden.network.interceptor.BaseUrlInterceptor] send the
 * request to [baseUrl] instead of the currently configured base URL.
 */
internal data class BaseUrlOverride(
    val baseUrl: String,
)
