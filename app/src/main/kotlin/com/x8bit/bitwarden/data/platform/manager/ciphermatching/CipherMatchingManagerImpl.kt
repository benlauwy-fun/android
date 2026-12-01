package com.x8bit.bitwarden.data.platform.manager.ciphermatching

import com.bitwarden.vault.CipherListView
import com.bitwarden.vault.LoginUriView
import com.bitwarden.vault.UriMatchType
import com.x8bit.bitwarden.data.autofill.util.login
import com.x8bit.bitwarden.data.platform.manager.ResourceCacheManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import com.x8bit.bitwarden.data.platform.util.firstWithTimeoutOrNull
import com.x8bit.bitwarden.data.platform.util.getDomainOrNull
import com.x8bit.bitwarden.data.platform.util.getHostOrNull
import com.x8bit.bitwarden.data.platform.util.getHostWithPortOrNull
import com.x8bit.bitwarden.data.platform.util.hasPort
import com.x8bit.bitwarden.data.platform.util.isAndroidApp
import com.x8bit.bitwarden.data.platform.util.regexOrNull
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.DomainsData
import com.x8bit.bitwarden.ui.platform.feature.settings.autofill.util.toSdkUriMatchType
import kotlinx.coroutines.flow.mapNotNull

/**
 * The duration, in milliseconds, we should wait while retrieving domain data before we proceed.
 */
private const val GET_DOMAINS_TIMEOUT_MS: Long = 1_000L

/**
 * The default [CipherMatchingManager] implementation. This class is responsible for matching
 * ciphers based on special criteria.
 */
class CipherMatchingManagerImpl(
    private val resourceCacheManager: ResourceCacheManager,
    private val settingsRepository: SettingsRepository,
    private val vaultRepository: VaultRepository,
) : CipherMatchingManager {
    override suspend fun filterCiphersForMatches(
        cipherListViews: List<CipherListView>,
        matchUri: String,
    ): List<CipherListView> {
        val equivalentDomainsData = vaultRepository
            .domainsStateFlow
            .mapNotNull { it.data }
            .firstWithTimeoutOrNull(timeMillis = GET_DOMAINS_TIMEOUT_MS)
            ?: return emptyList()

        val isAndroidApp = matchUri.isAndroidApp()
        val defaultUriMatchType = settingsRepository.defaultUriMatchType.toSdkUriMatchType()
        val domain = matchUri
            .takeUnless { isAndroidApp }
            ?.getDomainOrNull(resourceCacheManager = resourceCacheManager)
            ?.lowercase()

        // Retrieve domains that are considered equivalent to the specified matchUri for cipher
        // comparison. If a cipher doesn't have a URI matching the matchUri, but matches a domain in
        // matchingDomains, it's considered a match.
        val matchingDomains = getMatchingDomains(
            domainsData = equivalentDomainsData,
            isAndroidApp = isAndroidApp,
            matchDomain = domain,
            matchUri = matchUri,
        )

        return cipherListViews.filter { cipherListView ->
            checkForCipherMatch(
                resourceCacheManager = resourceCacheManager,
                cipherListView = cipherListView,
                defaultUriMatchType = defaultUriMatchType,
                isAndroidApp = isAndroidApp,
                matchUri = matchUri,
                matchingDomains = matchingDomains,
            )
        }
    }
}

/**
 * Returns a list of domains that match the specified domain. If the domain is contained within
 * the [DomainsData], this will return all matching domains. Otherwise, it will return
 * [matchDomain] or [matchUri] depending on [isAndroidApp].
 *
 * An Android app is only linked to other domains when its exact `androidapp://` URI is part of an
 * equivalent domains group. No web domain is ever derived from a package name, since anyone can
 * publish an app under any package name.
 */
private fun getMatchingDomains(
    domainsData: DomainsData,
    isAndroidApp: Boolean,
    matchDomain: String?,
    matchUri: String,
): List<String> {
    val matchKey = (if (isAndroidApp) matchUri else matchDomain) ?: return emptyList()
    val equivalentDomainsList = domainsData
        .equivalentDomains
        .plus(
            elements = domainsData
                .globalEquivalentDomains
                .filterNot { it.isExcluded }
                .map { it.domains },
        )

    return equivalentDomainsList
        .filter { equivalentDomains -> equivalentDomains.contains(matchKey) }
        .flatten()
        // If there are no equivalent domains, add a version of the original URI to the list.
        .ifEmpty { listOf(matchKey) }
}

/**
 * Check to see if [cipherListView] matches [matchUri].
 *
 * @param cipherListView The cipher to be judged for a match.
 * @param resourceCacheManager The [ResourceCacheManager] for fetching cached resources.
 * @param defaultUriMatchType The global default [UriMatchType].
 * @param isAndroidApp Whether the [matchUri] belongs to an Android app.
 * @param matchingDomains The set of domains that match the domain of [matchUri].
 * @param matchUri The uri that this cipher is being matched to.
 */
@Suppress("LongParameterList")
private fun checkForCipherMatch(
    resourceCacheManager: ResourceCacheManager,
    cipherListView: CipherListView,
    defaultUriMatchType: UriMatchType,
    isAndroidApp: Boolean,
    matchingDomains: List<String>,
    matchUri: String,
): Boolean =
    cipherListView
        .login
        ?.uris
        ?.any { loginUriView ->
            loginUriView.checkForMatch(
                resourceCacheManager = resourceCacheManager,
                defaultUriMatchType = defaultUriMatchType,
                isAndroidApp = isAndroidApp,
                matchingDomains = matchingDomains,
                matchUri = matchUri,
            )
        }
        ?: false

/**
 * Check to see if this [LoginUriView] matches [matchUri].
 *
 * @param resourceCacheManager The [ResourceCacheManager] for fetching cached resources.
 * @param defaultUriMatchType The global default [UriMatchType].
 * @param isAndroidApp Whether the [matchUri] belongs to an Android app.
 * @param matchingDomains The set of domains that match the domain of [matchUri].
 * @param matchUri The uri that this [LoginUriView] is being matched to.
 */
private fun LoginUriView.checkForMatch(
    resourceCacheManager: ResourceCacheManager,
    defaultUriMatchType: UriMatchType,
    isAndroidApp: Boolean,
    matchingDomains: List<String>,
    matchUri: String,
): Boolean {
    val matchType = this.match ?: defaultUriMatchType
    val loginViewUri = this.uri

    return if (!loginViewUri.isNullOrBlank()) {
        when (matchType) {
            UriMatchType.DOMAIN -> {
                checkUriForDomainMatch(
                    resourceCacheManager = resourceCacheManager,
                    matchingDomains = matchingDomains,
                    uri = loginViewUri,
                )
            }

            UriMatchType.EXACT -> loginViewUri == matchUri

            UriMatchType.HOST -> {
                // An app package name and a web host are different namespaces.
                if (loginViewUri.isAndroidApp() != isAndroidApp) {
                    false
                } else if (loginViewUri.hasPort() && matchUri.hasPort()) {
                    val loginUriHost = loginViewUri.getHostWithPortOrNull()
                    val matchUriHost = matchUri.getHostWithPortOrNull()
                    matchUriHost != null && loginUriHost == matchUriHost
                } else {
                    val loginUriHost = loginViewUri.getHostOrNull()
                    val matchUriHost = matchUri.getHostOrNull()
                    matchUriHost != null && loginUriHost == matchUriHost
                }
            }

            UriMatchType.NEVER -> false

            UriMatchType.REGULAR_EXPRESSION -> {
                regexOrNull(loginViewUri, RegexOption.IGNORE_CASE)
                    ?.let { matchUri.matches(it) }
                    ?: false
            }

            UriMatchType.STARTS_WITH -> matchUri.startsWith(loginViewUri)
        }
    } else {
        false
    }
}

/**
 * Check to see if [uri] matches [matchingDomains].
 *
 * An `androidapp://` [uri] only matches when it is listed verbatim; package names are never parsed
 * as web domains.
 */
private fun checkUriForDomainMatch(
    resourceCacheManager: ResourceCacheManager,
    matchingDomains: List<String>,
    uri: String,
): Boolean = when {
    matchingDomains.contains(uri) -> true
    uri.isAndroidApp() -> false
    else -> {
        uri
            .getDomainOrNull(resourceCacheManager = resourceCacheManager)
            ?.lowercase()
            ?.let { matchingDomains.contains(it) }
            ?: false
    }
}
