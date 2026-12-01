package com.x8bit.bitwarden.data.autofill.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ViewNodeTraversalDataExtensionsTest {
    @Test
    fun `buildUri should combine the scheme and domain`() {
        assertEquals(
            "androidapp://com.x8bit.bitwarden",
            buildUri(domain = "com.x8bit.bitwarden", scheme = "androidapp"),
        )
    }
}
