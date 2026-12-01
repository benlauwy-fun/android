package com.x8bit.bitwarden.data.platform.error

/**
 * An exception indicating that an organization public key has not been confirmed by the user, or
 * does not match the one the user confirmed.
 */
class UntrustedOrganizationKeyException : IllegalStateException(
    "The organization public key has not been confirmed by the user!",
)
