package com.bitwarden.network.service

import com.bitwarden.network.model.AuthRequestsResponseJson

/**
 * Provides an API for interacting with login approval / authentication requests.
 */
interface AuthRequestsService {
    /**
     * Gets the list of auth requests for the current user.
     */
    suspend fun getAuthRequests(): Result<AuthRequestsResponseJson>

    /**
     * Retrieves an existing auth request to see if a device has approved it.
     */
    suspend fun getAuthRequest(
        requestId: String,
    ): Result<AuthRequestsResponseJson.AuthRequest>

    /**
     * Updates an approval request.
     *
     * @param key The user key wrapped for the requester. Must be `null` when declining, so the
     * key never leaves the device for a request the user did not approve.
     */
    suspend fun updateAuthRequest(
        requestId: String,
        key: String?,
        masterPasswordHash: String?,
        deviceId: String,
        isApproved: Boolean,
    ): Result<AuthRequestsResponseJson.AuthRequest>
}
