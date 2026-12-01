package com.x8bit.bitwarden.data.autofill.manager

import java.security.SecureRandom
import java.util.Base64

private const val TOKEN_BYTE_SIZE: Int = 32
private const val MAX_TOKEN_COUNT: Int = 100

/**
 * The default implementation of [AutofillRequestTokenManager].
 *
 * Tokens are not consumed when checked because the OS may launch the same autofill
 * `PendingIntent` more than once. Only the most recent [MAX_TOKEN_COUNT] tokens are kept.
 */
class AutofillRequestTokenManagerImpl(
    private val secureRandom: SecureRandom = SecureRandom(),
) : AutofillRequestTokenManager {
    private val tokens: MutableSet<String> = LinkedHashSet()

    override fun createToken(): String {
        val bytes = ByteArray(TOKEN_BYTE_SIZE).also { secureRandom.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        synchronized(tokens) {
            tokens.add(token)
            while (tokens.size > MAX_TOKEN_COUNT) {
                tokens.remove(tokens.first())
            }
        }
        return token
    }

    override fun isValidToken(token: String?): Boolean =
        token != null && synchronized(tokens) { tokens.contains(token) }
}
