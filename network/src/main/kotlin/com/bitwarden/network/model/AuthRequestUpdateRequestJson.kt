package com.bitwarden.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Request body for updating an auth request.
 *
 * @property key The user key wrapped for the requester; `null` (omitted) when declining.
 */
@Serializable
data class AuthRequestUpdateRequestJson(
    @SerialName("key")
    val key: String?,

    @SerialName("masterPasswordHash")
    val masterPasswordHash: String?,

    @SerialName("deviceIdentifier")
    val deviceId: String,

    @SerialName("requestApproved")
    val isApproved: Boolean,
)
