package com.x8bit.bitwarden.data.autofill.accessibility.util

import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import androidx.core.os.bundleOf
import com.bitwarden.annotation.OmitFromCoverage
import com.x8bit.bitwarden.data.autofill.accessibility.model.KnownUsernameField

private const val PACKAGE_NAME_BITWARDEN_PREFIX: String = "com.x8bit.bitwarden"
private const val PACKAGE_NAME_SYSTEM_UI: String = "com.android.systemui"
private const val PACKAGE_NAME_LAUNCHER_PARTIAL: String = "launcher"
private const val CLASS_NAME_WEB_VIEW: String = "android.webkit.WebView"
private const val EXTRAS_KEY_CHROME_ROLE: String = "AccessibilityNodeInfo.chromeRole"
private const val EXTRAS_KEY_GECKO_ROLE: String = "AccessibilityNodeInfo.geckoRole"
private const val MAX_ANCESTOR_DEPTH: Int = 500
private val NESTED_FRAME_CHROME_ROLES: List<String> = listOf("iframe", "iframePresentational")
private val NESTED_FRAME_GECKO_ROLES: List<String> = listOf("internal frame")
private val PACKAGE_NAME_BLOCK_LIST: List<String> = listOf(
    "com.google.android.googlequicksearchbox",
    "com.google.android.apps.nexuslauncher",
    "com.google.android.launcher",
    "com.computer.desktop.ui.launcher",
    "com.launcher.notelauncher",
    "com.anddoes.launcher",
    "com.actionlauncher.playstore",
    "ch.deletescape.lawnchair.plah",
    "com.microsoft.launcher",
    "com.teslacoilsw.launcher",
    "com.teslacoilsw.launcher.prime",
    "is.shortcut",
    "me.craftsapp.nlauncher",
    "com.ss.squarehome2",
    "com.treydev.pns",
)

/**
 * Returns true if the event is for an unsupported package.
 */
val AccessibilityNodeInfo.shouldSkipPackage: Boolean
    get() {
        val packageName = this.packageName.takeUnless { it.isNullOrBlank() } ?: return true
        if (packageName.startsWith(prefix = PACKAGE_NAME_BITWARDEN_PREFIX)) return true
        if (packageName.contains(other = PACKAGE_NAME_LAUNCHER_PARTIAL, ignoreCase = true)) {
            return true
        }
        return PACKAGE_NAME_BLOCK_LIST.contains(packageName)
    }

/**
 * Returns true if the event is from the system UI package.
 */
val AccessibilityNodeInfo.isSystemPackage: Boolean
    get() = this.packageName == PACKAGE_NAME_SYSTEM_UI

/**
 * Returns true if this [AccessibilityNodeInfo] sits inside a nested frame, such as an `iframe`
 * embedded in a web page, or inside a web view nested in another web view. The origin of a nested
 * frame cannot be verified against the URL bar, so its fields must never be autofilled.
 *
 * Returns true when the ancestor chain is deeper than [MAX_ANCESTOR_DEPTH] so that an unverifiable
 * node is treated as unsafe.
 */
val AccessibilityNodeInfo.isInNestedFrame: Boolean
    get() {
        var webViewCount = 0
        var ancestor: AccessibilityNodeInfo? = this.parent
        repeat(times = MAX_ANCESTOR_DEPTH) {
            val node = ancestor ?: return false
            if (node.isNestedFrameContainer) return true
            if (node.className?.toString() == CLASS_NAME_WEB_VIEW && ++webViewCount > 1) {
                return true
            }
            ancestor = node.parent
        }
        return ancestor != null
    }

/**
 * Returns true if this [AccessibilityNodeInfo] is a frame container exposed by a supported
 * browser engine (Chromium sets the `chromeRole` extra, GeckoView sets the `geckoRole` extra).
 */
private val AccessibilityNodeInfo.isNestedFrameContainer: Boolean
    get() {
        val extras = this.extras
        val chromeRole = extras.getCharSequence(EXTRAS_KEY_CHROME_ROLE)?.toString()
        val geckoRole = extras.getCharSequence(EXTRAS_KEY_GECKO_ROLE)?.toString()
        return chromeRole in NESTED_FRAME_CHROME_ROLES || geckoRole in NESTED_FRAME_GECKO_ROLES
    }

/**
 * Returns true if this [AccessibilityNodeInfo] is a field that is safe to autofill: it is visible
 * to the user and it is not inside a nested frame.
 */
val AccessibilityNodeInfo.isSafeToFill: Boolean
    get() = isVisibleToUser && !isInNestedFrame

/**
 * Fills the [AccessibilityNodeInfo] text field with the [value] provided.
 */
@OmitFromCoverage
fun AccessibilityNodeInfo.fillTextField(value: String?) {
    performAction(
        AccessibilityNodeInfo.ACTION_SET_TEXT,
        bundleOf(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE to value),
    )
}

/**
 * Determines if the [AccessibilityNodeInfo] is an instance of an EditText.
 */
val AccessibilityNodeInfo.isEditText: Boolean
    get() = className
        ?.let {
            try {
                Class.forName(it.toString())
            } catch (e: ClassNotFoundException) {
                null
            }
        }
        ?.let { EditText::class.java.isAssignableFrom(it) }
        ?: (className?.contains(other = "EditText") == true)

/**
 * Determines if the [AccessibilityNodeInfo] is a username field.
 */
fun AccessibilityNodeInfo.isUsername(
    knownUsernameField: KnownUsernameField,
    uriPath: String,
): Boolean {
    knownUsernameField.accessOptions.map { options ->
        if (options.matchingStrategy.matches(uriPath, options.matchValue)) {
            options
                .usernameViewIds
                .firstOrNull { viewId -> viewId == this@isUsername.viewIdResourceName }
                ?.let { return true }
        }
    }
    return false
}
