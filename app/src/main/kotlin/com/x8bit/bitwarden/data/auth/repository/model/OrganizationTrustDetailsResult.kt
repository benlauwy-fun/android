package com.x8bit.bitwarden.data.auth.repository.model

/**
 * Models the result of getting the details the user needs to confirm before their vault key is
 * encrypted to an organization's public key.
 */
sealed class OrganizationTrustDetailsResult {
    /**
     * The organization details were retrieved.
     *
     * @property organizationId The ID of the organization.
     * @property publicKey The public key returned by the server for the organization.
     * @property fingerprint The fingerprint phrase of the [publicKey].
     * @property isResetPasswordEnabled Whether the organization requires account recovery
     * enrollment.
     * @property isTrusted Whether the user already confirmed this exact public key.
     */
    data class Success(
        val organizationId: String,
        val publicKey: String,
        val fingerprint: String,
        val isResetPasswordEnabled: Boolean,
        val isTrusted: Boolean,
    ) : OrganizationTrustDetailsResult()

    /**
     * The organization or public key returned by the server does not match the one the user
     * confirmed before.
     *
     * @property isResetPasswordEnabled Whether the organization requires account recovery
     * enrollment.
     */
    data class KeyMismatch(
        val isResetPasswordEnabled: Boolean,
    ) : OrganizationTrustDetailsResult()

    /**
     * There was an error getting the organization details.
     */
    data class Error(
        val error: Throwable,
    ) : OrganizationTrustDetailsResult()
}
