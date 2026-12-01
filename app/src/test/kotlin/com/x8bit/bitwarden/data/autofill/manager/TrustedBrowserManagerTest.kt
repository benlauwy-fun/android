package com.x8bit.bitwarden.data.autofill.manager

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import com.bitwarden.core.data.repository.model.DataState
import com.x8bit.bitwarden.data.credentials.model.PrivilegedAppAllowListJson
import com.x8bit.bitwarden.data.credentials.repository.PrivilegedAppRepository
import com.x8bit.bitwarden.data.credentials.util.createMockPrivilegedAppJson
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.security.MessageDigest

class TrustedBrowserManagerTest {

    private val mutableGoogleAppsFlow =
        MutableStateFlow<DataState<PrivilegedAppAllowListJson>>(DataState.Loading)
    private val mutableCommunityAppsFlow =
        MutableStateFlow<DataState<PrivilegedAppAllowListJson>>(DataState.Loading)
    private val mutableUserAppsFlow =
        MutableStateFlow<DataState<PrivilegedAppAllowListJson>>(DataState.Loading)
    private val privilegedAppRepository: PrivilegedAppRepository = mockk {
        every { googleTrustedPrivilegedAppsFlow } returns mutableGoogleAppsFlow
        every { communityTrustedAppsFlow } returns mutableCommunityAppsFlow
        every { userTrustedAppsFlow } returns mutableUserAppsFlow
    }
    private val signingInfo: SigningInfo = mockk {
        every { hasMultipleSigners() } returns false
        every { apkContentsSigners } returns arrayOf(
            mockk<Signature> { every { toByteArray() } returns CERT_BYTES },
        )
    }
    private val packageManager: PackageManager = mockk {
        every {
            getPackageInfo(BROWSER_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
        } returns PackageInfo().also { it.signingInfo = signingInfo }
    }

    private val trustedBrowserManager = TrustedBrowserManagerImpl(
        packageManager = packageManager,
        privilegedAppRepository = privilegedAppRepository,
    )

    @BeforeEach
    fun setup() {
        mutableGoogleAppsFlow.value = DataState.Loaded(allowList(CERT_FINGERPRINT))
        mutableCommunityAppsFlow.value = DataState.Loaded(PrivilegedAppAllowListJson(emptyList()))
        mutableUserAppsFlow.value = DataState.Loaded(PrivilegedAppAllowListJson(emptyList()))
    }

    @Test
    fun `isTrustedBrowser should return true when installed certificate matches allow list`() {
        assertTrue(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }

    @Test
    fun `isTrustedBrowser should return true when certificate matches user trusted list`() {
        mutableGoogleAppsFlow.value = DataState.Loaded(PrivilegedAppAllowListJson(emptyList()))
        mutableUserAppsFlow.value = DataState.Loaded(allowList(CERT_FINGERPRINT.lowercase()))

        assertTrue(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }

    @Test
    fun `isTrustedBrowser should return false when installed certificate does not match`() {
        mutableGoogleAppsFlow.value = DataState.Loaded(allowList("AA:BB"))

        assertFalse(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }

    @Test
    fun `isTrustedBrowser should return false when package is not on any allow list`() {
        assertFalse(trustedBrowserManager.isTrustedBrowser(packageName = "com.attacker"))
    }

    @Test
    fun `isTrustedBrowser should return false when allow lists are not loaded`() {
        mutableGoogleAppsFlow.value = DataState.Loading

        assertFalse(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }

    @Test
    fun `isTrustedBrowser should return false when package is not installed`() {
        every {
            packageManager.getPackageInfo(BROWSER_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
        } throws PackageManager.NameNotFoundException()

        assertFalse(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }

    @Test
    fun `isTrustedBrowser should return false when package has multiple signers`() {
        every { signingInfo.hasMultipleSigners() } returns true

        assertFalse(trustedBrowserManager.isTrustedBrowser(packageName = BROWSER_PACKAGE))
    }
}

private fun allowList(fingerprint: String): PrivilegedAppAllowListJson =
    PrivilegedAppAllowListJson(
        apps = listOf(
            createMockPrivilegedAppJson(
                number = 1,
                packageName = BROWSER_PACKAGE,
                signatures = listOf(
                    PrivilegedAppAllowListJson.PrivilegedAppJson.InfoJson.SignatureJson(
                        build = "release",
                        certFingerprintSha256 = fingerprint,
                    ),
                ),
            ),
        ),
    )

private const val BROWSER_PACKAGE = "com.android.chrome"
private val CERT_BYTES = byteArrayOf(1, 2, 3)
private val CERT_FINGERPRINT = MessageDigest
    .getInstance("SHA-256")
    .digest(CERT_BYTES)
    .joinToString(":") { "%02X".format(it) }
