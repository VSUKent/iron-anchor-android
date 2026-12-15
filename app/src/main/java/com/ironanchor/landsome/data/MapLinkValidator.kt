package com.ironanchor.landsome.data

import java.net.URI

sealed class MapLinkValidationResult {
    data class Valid(val normalizedUrl: String?) : MapLinkValidationResult()
    data class Invalid(val message: String) : MapLinkValidationResult()
}

/**
 * Validates optional detailed map links submitted by sellers/renters.
 * Only HTTPS links from trusted map providers are accepted to protect buyers.
 */
object MapLinkValidator {
    private const val MAX_LENGTH = 2048

    private val ALLOWED_EXACT_HOSTS = setOf(
        "maps.google.com",
        "maps.app.goo.gl",
        "openstreetmap.org",
        "www.openstreetmap.org",
        "osm.org",
        "www.osm.org",
        "maps.apple.com",
        "waze.com",
        "www.waze.com",
        "ul.waze.com",
    )

    private val GOOGLE_PREFIX_HOSTS = setOf(
        "google.com",
        "www.google.com",
        "google.com.ph",
        "www.google.com.ph",
        "goo.gl",
        "www.goo.gl",
    )

    fun validate(rawInput: String?): MapLinkValidationResult {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return MapLinkValidationResult.Valid(null)
        if (trimmed.length > MAX_LENGTH) {
            return MapLinkValidationResult.Invalid("Map link is too long (maximum 2048 characters).")
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return MapLinkValidationResult.Invalid("Map link cannot contain spaces. Paste the direct link URL.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return MapLinkValidationResult.Invalid("Enter a valid https:// map link.")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return MapLinkValidationResult.Invalid("Map link must start with https://.")
        }
        val host = uri.host?.lowercase()?.trimEnd('.').orEmpty()
        if (host.isBlank()) {
            return MapLinkValidationResult.Invalid("Enter a valid https:// map link.")
        }
        val path = uri.rawPath?.lowercase().orEmpty()
        val isAllowed = when {
            host in ALLOWED_EXACT_HOSTS -> true
            host.endsWith(".maps.google.com") -> true
            host in GOOGLE_PREFIX_HOSTS ->
                path == "/maps" || path.startsWith("/maps/") || path.startsWith("/maps?")
            else -> false
        }
        if (!isAllowed) {
            return MapLinkValidationResult.Invalid(
                "Use an https:// link from Google Maps, OpenStreetMap, Apple Maps, or Waze.",
            )
        }
        return MapLinkValidationResult.Valid(trimmed)
    }
}
