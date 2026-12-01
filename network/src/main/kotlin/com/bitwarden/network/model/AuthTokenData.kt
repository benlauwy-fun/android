package com.bitwarden.network.model

/**
 * Contains the access token and expiration data for a user.
 *
 * @property baseApiUrl The "/api" base URL of the server the account belongs to.
 * @property baseIdentityUrl The "/identity" base URL of the server the account belongs to.
 * @property baseEventsUrl The "/events" base URL of the server the account belongs to.
 */
data class AuthTokenData(
    val userId: String,
    val accessToken: String,
    val expiresAtSec: Long,
    val baseApiUrl: String,
    val baseIdentityUrl: String,
    val baseEventsUrl: String,
)
