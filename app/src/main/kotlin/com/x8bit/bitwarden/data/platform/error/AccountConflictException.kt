package com.x8bit.bitwarden.data.platform.error

/**
 * An exception indicating that a login response claims the user ID of an existing local account
 * that belongs to a different server or email.
 */
class AccountConflictException : IllegalStateException(
    "Login user ID matches an existing account from a different server or email!",
)
