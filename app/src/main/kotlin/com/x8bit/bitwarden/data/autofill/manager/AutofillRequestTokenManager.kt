package com.x8bit.bitwarden.data.autofill.manager

import com.x8bit.bitwarden.MainActivity

/**
 * Issues and checks the tokens that prove an autofill selection or save request sent to the
 * exported [MainActivity] was created by Bitwarden itself.
 *
 * Tokens only live in memory, so a request created by another app, or by a previous process,
 * is never trusted.
 */
interface AutofillRequestTokenManager {
    /**
     * Creates a new random token and registers it as valid.
     */
    fun createToken(): String

    /**
     * Returns `true` when the given [token] was created by [createToken] and has not expired.
     */
    fun isValidToken(token: String?): Boolean
}
