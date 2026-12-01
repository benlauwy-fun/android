package com.bitwarden.network.interceptor

import com.bitwarden.core.data.util.asFailure
import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.network.model.AuthTokenData
import com.bitwarden.network.provider.RefreshTokenProvider
import com.bitwarden.network.provider.TokenProvider
import com.bitwarden.network.util.HEADER_KEY_AUTHORIZATION
import com.bitwarden.network.util.HEADER_VALUE_BEARER_PREFIX
import com.bitwarden.network.util.parseJwtTokenDataOrNull
import okhttp3.Authenticator
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import timber.log.Timber
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val MISSING_PROVIDER_MESSAGE: String = "Refresh token provider is missing!"
private const val EXPIRATION_OFFSET_MINUTES: Long = 5L

/**
 * Interceptor responsible for adding the auth token(Bearer) to API requests.
 *
 * As an [Interceptor] and [Authenticator], it only sends or refreshes the active account's token
 * when the request is addressed to the server that account belongs to, so it must run after the
 * request's base URL has been set. The [staticUrlInterceptor] and [staticUrlAuthenticator] skip
 * that check and are only meant for requests whose URL does not come from the current environment.
 */
internal class AuthTokenManager(
    private val clock: Clock,
    private val authTokenProvider: AuthTokenProvider,
) : TokenProvider, Authenticator, Interceptor {
    var refreshTokenProvider: RefreshTokenProvider? = null

    /**
     * An [Interceptor] that adds the active account's token regardless of the request's URL.
     */
    val staticUrlInterceptor: Interceptor = Interceptor { chain ->
        intercept(chain = chain, requireAccountServer = false)
    }

    /**
     * An [Authenticator] that refreshes the account's token regardless of the request's URL.
     */
    val staticUrlAuthenticator: Authenticator = Authenticator { _, response ->
        authenticate(response = response, requireAccountServer = false)
    }

    @Synchronized
    override fun getAccessToken(
        userId: String,
    ): String? = authTokenProvider
        .getAuthTokenDataOrNull(userId = userId)
        ?.let { getAccessToken(authTokenData = it).getOrNull() }

    override fun authenticate(
        route: Route?,
        response: Response,
    ): Request? = authenticate(response = response, requireAccountServer = true)

    @Throws(IOException::class)
    override fun intercept(
        chain: Interceptor.Chain,
    ): Response = intercept(chain = chain, requireAccountServer = true)

    @Synchronized
    private fun authenticate(
        response: Response,
        requireAccountServer: Boolean,
    ): Request? {
        if (response.shouldSkipAuthentication()) {
            // If the same request keeps failing, let's just let the 401 pass through.
            return null
        }
        val accessToken = response
            .request
            .header(name = HEADER_KEY_AUTHORIZATION)
            ?.substringAfter(delimiter = HEADER_VALUE_BEARER_PREFIX)
            ?: return null
        val userId = parseJwtTokenDataOrNull(accessToken)?.userId
        return when {
            userId == null -> {
                // We are unable to get the user ID, let's just let the 401 pass through.
                null
            }

            requireAccountServer && !isAccountServer(userId, response.request.url) -> {
                Timber.w("Not refreshing token for a server the account does not belong to.")
                null
            }

            else -> {
                Timber.d("Attempting to refresh token due to unauthorized")
                refreshTokenProvider
                    ?.refreshAccessTokenSynchronously(userId = userId)
                    ?.fold(
                        onFailure = { null },
                        onSuccess = { newAccessToken ->
                            response
                                .request
                                .newBuilder()
                                .header(
                                    name = HEADER_KEY_AUTHORIZATION,
                                    value = "$HEADER_VALUE_BEARER_PREFIX$newAccessToken",
                                )
                                .build()
                        },
                    )
            }
        }
    }

    @Throws(IOException::class)
    private fun intercept(
        chain: Interceptor.Chain,
        requireAccountServer: Boolean,
    ): Response {
        val token = getAccessToken(
            url = chain.request().url.takeIf { requireAccountServer },
        ) ?: run {
            Timber.w("Auth token is missing! Proceeding without token.")
            return chain.proceed(chain.request())
        }
        val request = chain
            .request()
            .newBuilder()
            .addHeader(
                name = HEADER_KEY_AUTHORIZATION,
                value = "${HEADER_VALUE_BEARER_PREFIX}$token",
            )
            .build()
        return chain.proceed(request)
    }

    /**
     * Returns the active account's access token, or `null` if there is none or if a [url] is
     * given and it is not on the server the active account belongs to.
     */
    @Synchronized
    @Throws(IOException::class)
    private fun getAccessToken(url: HttpUrl?): String? = authTokenProvider
        .getAuthTokenDataOrNull()
        ?.takeIf { url == null || it.isForServerOf(url = url) }
        ?.let { authTokenData ->
            getAccessToken(authTokenData = authTokenData).getOrElse { throw it.toIoException() }
        }

    @Synchronized
    private fun getAccessToken(authTokenData: AuthTokenData): Result<String> {
        val expirationTime = Instant
            .ofEpochSecond(authTokenData.expiresAtSec)
            .minus(EXPIRATION_OFFSET_MINUTES, ChronoUnit.MINUTES)
        return if (clock.instant().isAfter(expirationTime)) {
            Timber.d("Attempting to refresh token due to expiration")
            refreshTokenProvider
                ?.refreshAccessTokenSynchronously(userId = authTokenData.userId)
                ?: IOException(IllegalStateException(MISSING_PROVIDER_MESSAGE)).asFailure()
        } else {
            authTokenData.accessToken.asSuccess()
        }
    }

    private fun isAccountServer(userId: String, url: HttpUrl): Boolean =
        authTokenProvider
            .getAuthTokenDataOrNull(userId = userId)
            ?.isForServerOf(url = url) == true

    private fun Response.shouldSkipAuthentication(): Boolean = this.priorResponse != null
}

/**
 * Indicates if the [url] is under one of the base URLs of the server this token belongs to.
 */
private fun AuthTokenData.isForServerOf(url: HttpUrl): Boolean =
    listOf(baseApiUrl, baseIdentityUrl, baseEventsUrl).any { url.isUnder(baseUrl = it) }

private fun HttpUrl.isUnder(baseUrl: String): Boolean {
    val base = baseUrl.toHttpUrlOrNull() ?: return false
    val basePathSegments = base.pathSegments.dropLastWhile { it.isEmpty() }
    return scheme == base.scheme &&
        host == base.host &&
        port == base.port &&
        pathSegments.take(basePathSegments.size) == basePathSegments
}

/**
 * Helper method to ensure the exception is an [IOException].
 */
private fun Throwable.toIoException(): IOException =
    when (this) {
        is IOException -> this
        else -> IOException(this)
    }
