package com.x8bit.bitwarden.data.auth.manager

import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseApiUrl
import com.bitwarden.data.repository.util.baseEventsUrl
import com.bitwarden.data.repository.util.baseIdentityUrl
import com.bitwarden.data.repository.util.toEnvironmentUrlsOrDefault
import com.bitwarden.network.model.AuthTokenData
import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.EnvironmentDiskSource
import dagger.Lazy

/**
 * Default implementation of [AuthTokenManager].
 *
 * The token data is bound to the environment of the account it belongs to. No token data is
 * provided while an account addition is pending, or for the active account while the current
 * environment differs from the account's environment, since the current environment may then
 * point to a server the account does not belong to.
 */
class AuthTokenManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val environmentDiskSource: EnvironmentDiskSource,
    private val userStateManager: Lazy<UserStateManager>,
) : AuthTokenManager {

    override fun getAuthTokenDataOrNull(userId: String): AuthTokenData? {
        if (userStateManager.get().hasPendingAccountAddition) return null
        val userState = authDiskSource.userState ?: return null
        val account = userState.accounts[userId] ?: return null
        val accountTokens = authDiskSource
            .getAccountTokens(userId = userId)
            ?.takeIf { it.accessToken != null }
            ?: return null
        val environment = account.settings.environmentUrlData.toEnvironmentUrlsOrDefault()
        if (userState.activeUserId == userId && !environment.isCurrentEnvironment()) return null
        return AuthTokenData(
            userId = userId,
            accessToken = requireNotNull(accountTokens.accessToken),
            expiresAtSec = accountTokens.expiresAtSec,
            baseApiUrl = environment.baseApiUrl,
            baseIdentityUrl = environment.baseIdentityUrl,
            baseEventsUrl = environment.baseEventsUrl,
        )
    }

    override fun getAuthTokenDataOrNull(): AuthTokenData? = authDiskSource
        .userState
        ?.activeUserId
        ?.let(::getAuthTokenDataOrNull)

    private fun Environment.isCurrentEnvironment(): Boolean {
        val currentEnvironment = environmentDiskSource
            .preAuthEnvironmentUrlData
            .toEnvironmentUrlsOrDefault()
        return baseApiUrl == currentEnvironment.baseApiUrl &&
            baseIdentityUrl == currentEnvironment.baseIdentityUrl &&
            baseEventsUrl == currentEnvironment.baseEventsUrl
    }
}
