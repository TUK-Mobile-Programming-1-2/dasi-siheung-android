package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.BuildConfig
import java.net.URI

/**
 * Validated public web URLs and support contact for Google Play release compliance.
 * Empty defaults remain null until approved HTTPS URLs are injected via Gradle properties.
 */
object LegalConfig {
    val privacyPolicyUrl: String? get() = parseHttpsUrl(BuildConfig.PRIVACY_POLICY_URL)
    val termsOfServiceUrl: String? get() = parseHttpsUrl(BuildConfig.TERMS_OF_SERVICE_URL)
    val locationTermsUrl: String? get() = parseHttpsUrl(BuildConfig.LOCATION_TERMS_URL)
    val accountDeletionUrl: String? get() = parseHttpsUrl(BuildConfig.ACCOUNT_DELETION_URL)
    val supportEmail: String? get() = parseSupportEmail(BuildConfig.SUPPORT_EMAIL)

    fun urlForDocRoute(route: String): String? = when (route) {
        "terms" -> termsOfServiceUrl
        "privacy" -> privacyPolicyUrl
        "location" -> locationTermsUrl
        else -> null
    }
}

internal fun parseHttpsUrl(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (trimmed.any { it == '"' || it == '\\' || it.isISOControl() || it.isWhitespace() }) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
    return trimmed
}

internal fun parseSupportEmail(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (trimmed.any { it == '"' || it == '\\' || it.isISOControl() || it.isWhitespace() }) return null
    return trimmed.takeIf { EMAIL_REGEX.matches(it) }
}

private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
