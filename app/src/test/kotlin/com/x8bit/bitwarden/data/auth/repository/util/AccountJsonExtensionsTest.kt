package com.x8bit.bitwarden.data.auth.repository.util

import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.vault.repository.model.createMockAccountJson
import com.x8bit.bitwarden.data.vault.repository.model.createMockAccountJsonProfile
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccountJsonExtensionsTest {

    @Test
    fun `isSameAccountAs should return true for the same user ID, email and server`() {
        assertTrue(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    profile = ACCOUNT.profile.copy(email = EMAIL.uppercase()),
                ),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return true when the server URLs resolve to the same server`() {
        assertTrue(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    settings = AccountJson.Settings(
                        environmentUrlData = SELF_HOSTED.copy(
                            base = "$SELF_HOSTED_BASE_URL/",
                            icon = "https://icons.example.com",
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return true when the server URLs differ only by default port`() {
        assertTrue(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    settings = AccountJson.Settings(
                        environmentUrlData = SELF_HOSTED.copy(
                            base = "https://VAULT.example.com:443",
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return false for a different user ID`() {
        assertFalse(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(profile = ACCOUNT.profile.copy(userId = "otherUserId")),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return false for a different email`() {
        assertFalse(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(profile = ACCOUNT.profile.copy(email = "other@example.com")),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return false for a different server`() {
        assertFalse(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    settings = AccountJson.Settings(
                        environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
                    ),
                ),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return false for a different identity server`() {
        assertFalse(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    settings = AccountJson.Settings(
                        environmentUrlData = SELF_HOSTED.copy(
                            identity = "https://identity.attacker.example",
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `isSameAccountAs should return false for a different api server`() {
        assertFalse(
            ACCOUNT.isSameAccountAs(
                other = ACCOUNT.copy(
                    settings = AccountJson.Settings(
                        environmentUrlData = SELF_HOSTED.copy(
                            api = "https://api.attacker.example",
                        ),
                    ),
                ),
            ),
        )
    }
}

private const val EMAIL = "user@example.com"
private const val SELF_HOSTED_BASE_URL = "https://vault.example.com"
private val SELF_HOSTED = EnvironmentUrlDataJson(base = SELF_HOSTED_BASE_URL)
private val ACCOUNT = createMockAccountJson(
    number = 1,
    profile = createMockAccountJsonProfile(number = 1, email = EMAIL),
    settings = AccountJson.Settings(environmentUrlData = SELF_HOSTED),
)
