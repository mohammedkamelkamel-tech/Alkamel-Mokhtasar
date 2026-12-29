package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Safe utility helpers for opening saved site URLs/IPs in either the external browser
 * or in-app Custom Tabs, and copying decrypted credentials to the system clipboard securely.
 */
object SiteActions {

    private const val CUSTOM_TABS_TOOLBAR_COLOR = 0xFF1A1133.toInt()
    private const val CUSTOM_TABS_NAV_BAR_COLOR = 0xFF120B24.toInt()

    private val BLOCKED_SCHEMES = setOf(
        "javascript",
        "data",
        "vbscript",
        "file",
        "content",
        "intent",
        "tel",
        "sms",
        "mailto",
    )

    private val IPV4_REGEX = Regex(
        """^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(:\d{1,5})?(/.*)?$"""
    )

    /**
     * Normalizes a user-entered domain, URL, or IP address into a safe http/https [Uri].
     * Returns null if the input is blank, malformed, or uses a blocked/unsupported scheme.
     */
    fun normalizeSiteUrl(rawUrl: String): Uri? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        val lower = trimmed.lowercase()
        val hasScheme = lower.contains("://")
        val colonIndex = lower.indexOf(':')
        if (!hasScheme && colonIndex > 0) {
            val potentialScheme = lower.substring(0, colonIndex)
            if (potentialScheme in BLOCKED_SCHEMES) return null
        }

        val candidate = when {
            lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
            hasScheme -> return null
            isLocalOrIpAddress(lower) -> "http://$trimmed"
            else -> "https://$trimmed"
        }

        val parsed = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host
        if ((scheme != "http" && scheme != "https") || host.isNullOrBlank()) {
            return null
        }
        return parsed
    }

    /**
     * Opens a validated URL using either in-app Custom Tabs or the external default browser.
     * Falls back automatically to the external browser if Custom Tabs is unavailable.
     */
    fun openSite(context: Context, rawUrl: String, useCustomTabs: Boolean): Boolean {
        val uri = normalizeSiteUrl(rawUrl) ?: return false
        if (useCustomTabs) {
            val customTabsOpened = openInCustomTabs(context, uri)
            if (customTabsOpened) return true
        }
        return openUriInExternalBrowser(context, uri)
    }

    /**
     * Opens the validated http/https URL immediately in the device's default external browser.
     */
    fun openSiteInBrowser(context: Context, rawUrl: String): Boolean {
        val uri = normalizeSiteUrl(rawUrl) ?: return false
        return openUriInExternalBrowser(context, uri)
    }

    private fun openInCustomTabs(context: Context, uri: Uri): Boolean {
        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(CUSTOM_TABS_TOOLBAR_COLOR)
            .setNavigationBarColor(CUSTOM_TABS_NAV_BAR_COLOR)
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .build()

        val launchContext = context.findActivity() ?: context
        if (launchContext !is Activity) {
            customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            customTabsIntent.launchUrl(launchContext, uri)
            true
        }.getOrDefault(false)
    }

    private fun openUriInExternalBrowser(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private tailrec fun Context.findActivity(): Activity? {
        return when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }
    }

    /**
     * Copies text to the Android clipboard, marking sensitive values (such as passwords)
     * with EXTRA_IS_SENSITIVE on Android 13+ so plaintext is hidden from clipboard previews.
     */
    fun copyToClipboard(
        context: Context,
        label: String,
        value: String,
        isSensitive: Boolean,
    ): Boolean {
        if (value.isEmpty()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false

        val clip = ClipData.newPlainText(label, value).apply {
            if (isSensitive) {
                description.extras = PersistableBundle().apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    } else {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                }
            }
        }
        clipboard.setPrimaryClip(clip)
        return true
    }

    private fun isLocalOrIpAddress(lowerInput: String): Boolean {
        if (lowerInput.startsWith("localhost") &&
            (lowerInput.length == 9 || lowerInput[9] == ':' || lowerInput[9] == '/')
        ) {
            return true
        }
        val match = IPV4_REGEX.matchEntire(lowerInput) ?: return false
        val octets = (1..4).mapNotNull { match.groupValues[it].toIntOrNull() }
        return octets.size == 4 && octets.all { it in 0..255 }
    }
}
