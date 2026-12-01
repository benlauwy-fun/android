package com.x8bit.bitwarden.data.autofill.util

/**
 * Combine [domain] and [scheme] into a URI.
 */
fun buildUri(
    domain: String,
    scheme: String,
): String = "$scheme://$domain"
