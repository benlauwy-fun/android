package com.x8bit.bitwarden.data.auth.manager

import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.network.model.AuthTokenData
import com.bitwarden.network.model.KdfTypeJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountTokensJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.platform.datasource.disk.FakeEnvironmentDiskSource
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNull
import java.time.Instant

class AuthTokenManagerTest {

    private val fakeAuthDiskSource = FakeAuthDiskSource()
    private val fakeEnvironmentDiskSource = FakeEnvironmentDiskSource()
    private val userStateManager = mockk<UserStateManager> {
        every { hasPendingAccountAddition } returns false
    }
    private val authTokenManager = AuthTokenManagerImpl(
        authDiskSource = fakeAuthDiskSource,
        environmentDiskSource = fakeEnvironmentDiskSource,
        userStateManager = { userStateManager },
    )

    @Nested
    inner class EnvironmentBinding {
        @Test
        fun `returns token data with the base URLs of the account's environment`() {
            val environmentUrlData = EnvironmentUrlDataJson(base = "https://vault.example.com")
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData = environmentUrlData
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.withEnvironment(environmentUrlData)
            fakeAuthDiskSource.storeAccountTokens(userId = USER_ID, accountTokens = TOKENS)

            assertEquals(
                AuthTokenData(
                    userId = USER_ID,
                    accessToken = ACCESS_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                    baseApiUrl = "https://vault.example.com/api",
                    baseIdentityUrl = "https://vault.example.com/identity",
                    baseEventsUrl = "https://vault.example.com/events",
                ),
                authTokenManager.getAuthTokenDataOrNull(),
            )
        }

        @Test
        fun `returns null while an account addition is pending`() {
            every { userStateManager.hasPendingAccountAddition } returns true
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(userId = USER_ID, accountTokens = TOKENS)

            assertNull(authTokenManager.getAuthTokenDataOrNull())
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `returns null for the active account when the current environment differs`() {
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData =
                EnvironmentUrlDataJson(base = "https://attacker.example.com")
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(userId = USER_ID, accountTokens = TOKENS)

            assertNull(authTokenManager.getAuthTokenDataOrNull())
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `returns token data for an inactive account when the current environment differs`() {
            val otherUserId = "otherUserId"
            fakeEnvironmentDiskSource.preAuthEnvironmentUrlData =
                EnvironmentUrlDataJson(base = "https://attacker.example.com")
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.copy(
                accounts = mapOf(USER_ID to ACCOUNT, otherUserId to ACCOUNT),
            )
            fakeAuthDiskSource.storeAccountTokens(userId = otherUserId, accountTokens = TOKENS)

            assertEquals(
                "https://api.bitwarden.com",
                authTokenManager.getAuthTokenDataOrNull(userId = otherUserId)?.baseApiUrl,
            )
        }
    }

    @Nested
    inner class WithUserId {
        @Test
        fun `UserState is null`() {
            fakeAuthDiskSource.userState = null
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `Account tokens are null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.copy(
                accounts = mapOf(USER_ID to ACCOUNT.copy(tokens = null)),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `Access token is null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.copy(
                accounts = mapOf(
                    USER_ID to ACCOUNT.copy(
                        tokens = AccountTokensJson(
                            accessToken = null,
                            refreshToken = null,
                        ),
                    ),
                ),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `getActiveAccessTokenOrNull should return null if user access token is null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(
                userId = USER_ID,
                accountTokens = AccountTokensJson(
                    accessToken = null,
                    refreshToken = REFRESH_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                ),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = USER_ID))
        }

        @Test
        fun `getActiveAccessTokenOrNull should return access token`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(
                userId = USER_ID,
                accountTokens = AccountTokensJson(
                    accessToken = ACCESS_TOKEN,
                    refreshToken = REFRESH_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                ),
            )
            assertEquals(
                AuthTokenData(
                    userId = USER_ID,
                    accessToken = ACCESS_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                    baseApiUrl = "https://api.bitwarden.com",
                    baseIdentityUrl = "https://identity.bitwarden.com",
                    baseEventsUrl = "https://events.bitwarden.com",
                ),
                authTokenManager.getAuthTokenDataOrNull(userId = USER_ID),
            )
        }

        @Test
        fun `getActiveAccessTokenOrNull should return null for unknown userId`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(
                userId = USER_ID,
                accountTokens = AccountTokensJson(
                    accessToken = ACCESS_TOKEN,
                    refreshToken = REFRESH_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                ),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull(userId = "unknown_user_id"))
        }
    }

    @Nested
    inner class WithoutUserId {
        @Test
        fun `UserState is null`() {
            fakeAuthDiskSource.userState = null
            assertNull(authTokenManager.getAuthTokenDataOrNull())
        }

        @Test
        fun `Account tokens are null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.copy(
                accounts = mapOf(USER_ID to ACCOUNT.copy(tokens = null)),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull())
        }

        @Test
        fun `Access token is null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE.copy(
                accounts = mapOf(
                    USER_ID to ACCOUNT.copy(
                        tokens = AccountTokensJson(
                            accessToken = null,
                            refreshToken = null,
                        ),
                    ),
                ),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull())
        }

        @Test
        fun `getActiveAccessTokenOrNull should return null if user access token is null`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(
                userId = USER_ID,
                accountTokens = AccountTokensJson(
                    accessToken = null,
                    refreshToken = REFRESH_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                ),
            )
            assertNull(authTokenManager.getAuthTokenDataOrNull())
        }

        @Test
        fun `getActiveAccessTokenOrNull should return active user access token`() {
            fakeAuthDiskSource.userState = SINGLE_USER_STATE
            fakeAuthDiskSource.storeAccountTokens(
                userId = USER_ID,
                accountTokens = AccountTokensJson(
                    accessToken = ACCESS_TOKEN,
                    refreshToken = REFRESH_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                ),
            )
            assertEquals(
                AuthTokenData(
                    userId = USER_ID,
                    accessToken = ACCESS_TOKEN,
                    expiresAtSec = EXPIRES_AT_SEC,
                    baseApiUrl = "https://api.bitwarden.com",
                    baseIdentityUrl = "https://identity.bitwarden.com",
                    baseEventsUrl = "https://events.bitwarden.com",
                ),
                authTokenManager.getAuthTokenDataOrNull(),
            )
        }
    }
}

private const val EMAIL: String = "test@bitwarden.com"
private const val USER_ID: String = "2a135b23-e1fb-42c9-bec3-573857bc8181"
private const val ACCESS_TOKEN: String = "accessToken"
private const val REFRESH_TOKEN: String = "refreshToken"
private const val EXPIRES_AT_SEC: Long = 3600
private val ACCOUNT: AccountJson = AccountJson(
    profile = AccountJson.Profile(
        userId = USER_ID,
        email = EMAIL,
        isEmailVerified = true,
        name = "Bitwarden Tester",
        hasPremiumPersonally = false,
        hasPremiumFromOrganization = null,
        stamp = null,
        organizationId = null,
        avatarColorHex = null,
        forcePasswordResetReason = null,
        kdfType = KdfTypeJson.ARGON2_ID,
        kdfIterations = 600000,
        kdfMemory = 16,
        kdfParallelism = 4,
        userDecryptionOptions = null,
        isTwoFactorEnabled = false,
        creationDate = Instant.parse("2024-09-13T01:00:00.00Z"),
    ),
    tokens = AccountTokensJson(
        accessToken = ACCESS_TOKEN,
        refreshToken = REFRESH_TOKEN,
        expiresAtSec = EXPIRES_AT_SEC,
    ),
    settings = AccountJson.Settings(
        environmentUrlData = null,
    ),
)
private val SINGLE_USER_STATE: UserStateJson = UserStateJson(
    activeUserId = USER_ID,
    accounts = mapOf(
        USER_ID to ACCOUNT,
    ),
)

private val TOKENS: AccountTokensJson = AccountTokensJson(
    accessToken = ACCESS_TOKEN,
    refreshToken = REFRESH_TOKEN,
    expiresAtSec = EXPIRES_AT_SEC,
)

private fun UserStateJson.withEnvironment(
    environmentUrlData: EnvironmentUrlDataJson,
): UserStateJson = copy(
    accounts = accounts.mapValues { (_, account) ->
        account.copy(settings = AccountJson.Settings(environmentUrlData = environmentUrlData))
    },
)
