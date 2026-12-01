package com.x8bit.bitwarden.data.autofill.manager

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutofillRequestTokenManagerTest {
    private val autofillRequestTokenManager: AutofillRequestTokenManager =
        AutofillRequestTokenManagerImpl()

    @Test
    fun `isValidToken should return true for a created token`() {
        val token = autofillRequestTokenManager.createToken()

        assertTrue(autofillRequestTokenManager.isValidToken(token = token))
        // Tokens are reusable because the OS may launch the same PendingIntent more than once.
        assertTrue(autofillRequestTokenManager.isValidToken(token = token))
    }

    @Test
    fun `isValidToken should return false for a null or unknown token`() {
        autofillRequestTokenManager.createToken()

        assertFalse(autofillRequestTokenManager.isValidToken(token = null))
        assertFalse(autofillRequestTokenManager.isValidToken(token = ""))
        assertFalse(autofillRequestTokenManager.isValidToken(token = "forged-token"))
    }

    @Test
    fun `isValidToken should return false for a token from another instance`() {
        val token = AutofillRequestTokenManagerImpl().createToken()

        assertFalse(autofillRequestTokenManager.isValidToken(token = token))
    }

    @Test
    fun `createToken should return unique tokens`() {
        assertNotEquals(
            autofillRequestTokenManager.createToken(),
            autofillRequestTokenManager.createToken(),
        )
    }

    @Test
    fun `createToken should evict only the oldest token when more than 100 tokens are stored`() {
        val oldestToken = autofillRequestTokenManager.createToken()
        val secondToken = autofillRequestTokenManager.createToken()
        repeat(times = 99) { autofillRequestTokenManager.createToken() }

        assertFalse(autofillRequestTokenManager.isValidToken(token = oldestToken))
        assertTrue(autofillRequestTokenManager.isValidToken(token = secondToken))
    }
}
