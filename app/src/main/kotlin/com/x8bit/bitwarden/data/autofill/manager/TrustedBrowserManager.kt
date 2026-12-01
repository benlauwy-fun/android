package com.x8bit.bitwarden.data.autofill.manager

/**
 * Decides whether an app is a browser that may report the web domain of the page it shows.
 */
interface TrustedBrowserManager {
    /**
     * Returns true if [packageName] is installed and its signing certificate matches an entry for
     * that package in the Google, community or user-trusted privileged app allow lists.
     */
    fun isTrustedBrowser(packageName: String): Boolean
}
