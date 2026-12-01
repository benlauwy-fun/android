package com.x8bit.bitwarden.data.auth.repository.util

import com.bitwarden.crypto.Kdf
import com.bitwarden.data.repository.util.baseApiUrl
import com.bitwarden.data.repository.util.baseIdentityUrl
import com.bitwarden.data.repository.util.toEnvironmentUrlsOrDefault
import com.bitwarden.network.model.KdfJson
import com.bitwarden.network.model.KdfTypeJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.util.KdfParamsConstants
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Convert [AccountJson.Profile] to [Kdf] params for use with Bitwarden SDK.
 */
fun AccountJson.Profile.toSdkParams(): Kdf {
    return when (this.kdfType) {
        KdfTypeJson.ARGON2_ID -> Kdf.Argon2id(
            iterations = (kdfIterations ?: KdfParamsConstants.DEFAULT_ARGON2_ITERATIONS).toUInt(),
            memory = (kdfMemory ?: KdfParamsConstants.DEFAULT_ARGON2_MEMORY).toUInt(),
            parallelism = (kdfParallelism ?: KdfParamsConstants.DEFAULT_ARGON2_PARALLELISM)
                .toUInt(),
        )

        KdfTypeJson.PBKDF2_SHA256 -> Kdf.Pbkdf2(
            iterations = (kdfIterations ?: KdfParamsConstants.DEFAULT_PBKDF2_ITERATIONS).toUInt(),
        )

        else -> Kdf.Pbkdf2(iterations = KdfParamsConstants.DEFAULT_PBKDF2_ITERATIONS.toUInt())
    }
}

/**
 * Convert [AccountJson.Profile] to [KdfJson] params for use with Bitwarden network requests.
 */
fun AccountJson.Profile.toKdfRequestModel(): KdfJson =
    when (val kdfType = this.kdfType ?: KdfTypeJson.PBKDF2_SHA256) {
        KdfTypeJson.ARGON2_ID -> KdfJson(
            kdfType = kdfType,
            iterations = this.kdfIterations ?: KdfParamsConstants.DEFAULT_ARGON2_ITERATIONS,
            memory = this.kdfMemory ?: KdfParamsConstants.DEFAULT_ARGON2_MEMORY,
            parallelism = this.kdfParallelism ?: KdfParamsConstants.DEFAULT_ARGON2_PARALLELISM,
        )

        KdfTypeJson.PBKDF2_SHA256 -> KdfJson(
            kdfType = kdfType,
            iterations = this.kdfIterations ?: KdfParamsConstants.DEFAULT_PBKDF2_ITERATIONS,
            memory = this.kdfMemory,
            parallelism = this.kdfParallelism,
        )
    }

/**
 * Returns `true` if this [AccountJson] and [other] have the same user ID and email and belong to
 * the same server.
 */
fun AccountJson.isSameAccountAs(other: AccountJson): Boolean {
    val environment = this.settings.environmentUrlData.toEnvironmentUrlsOrDefault()
    val otherEnvironment = other.settings.environmentUrlData.toEnvironmentUrlsOrDefault()
    return this.profile.userId == other.profile.userId &&
        this.profile.email.equals(other.profile.email, ignoreCase = true) &&
        environment.baseIdentityUrl.isSameUrlAs(otherEnvironment.baseIdentityUrl) &&
        environment.baseApiUrl.isSameUrlAs(otherEnvironment.baseApiUrl)
}

private fun String.isSameUrlAs(other: String): Boolean =
    this.normalizedUrl == other.normalizedUrl

private val String.normalizedUrl: String
    get() = (this.toHttpUrlOrNull()?.toString() ?: this).trimEnd('/')
