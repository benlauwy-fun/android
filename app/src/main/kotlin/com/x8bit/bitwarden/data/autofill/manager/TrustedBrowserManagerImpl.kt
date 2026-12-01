package com.x8bit.bitwarden.data.autofill.manager

import android.content.pm.PackageManager
import com.x8bit.bitwarden.data.credentials.model.PrivilegedAppAllowListJson
import com.x8bit.bitwarden.data.credentials.repository.PrivilegedAppRepository
import timber.log.Timber
import java.security.MessageDigest

private const val ANDROID_APP_TYPE = "android"
private const val SHA_ALGORITHM = "SHA-256"

/**
 * The default [TrustedBrowserManager] implementation. A browser is trusted only when the
 * certificate it is installed with matches a pinned fingerprint from a privileged app allow list.
 */
class TrustedBrowserManagerImpl(
    private val packageManager: PackageManager,
    private val privilegedAppRepository: PrivilegedAppRepository,
) : TrustedBrowserManager {

    override fun isTrustedBrowser(packageName: String): Boolean {
        val pinnedFingerprints = listOfNotNull(
            privilegedAppRepository.googleTrustedPrivilegedAppsFlow.value.data,
            privilegedAppRepository.communityTrustedAppsFlow.value.data,
            privilegedAppRepository.userTrustedAppsFlow.value.data,
        )
            .flatMap { it.fingerprintsFor(packageName = packageName) }
        if (pinnedFingerprints.isEmpty()) return false
        val installedFingerprint = getSigningCertificateFingerprintOrNull(packageName)
            ?: return false
        return pinnedFingerprints.any { it.equals(installedFingerprint, ignoreCase = true) }
    }

    private fun getSigningCertificateFingerprintOrNull(packageName: String): String? {
        val signingInfo = try {
            packageManager
                .getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo
        } catch (_: PackageManager.NameNotFoundException) {
            Timber.w("Unable to find package to verify browser signature")
            null
        }
            ?: return null
        if (signingInfo.hasMultipleSigners()) return null
        val signature = signingInfo.apkContentsSigners.firstOrNull() ?: return null
        return MessageDigest
            .getInstance(SHA_ALGORITHM)
            .digest(signature.toByteArray())
            .joinToString(":") { "%02X".format(it) }
    }
}

private fun PrivilegedAppAllowListJson.fingerprintsFor(packageName: String): List<String> =
    apps
        .filter { it.type == ANDROID_APP_TYPE && it.info.packageName == packageName }
        .flatMap { app -> app.info.signatures.map { it.certFingerprintSha256 } }
