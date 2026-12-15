package com.ironanchor.landsome.data

import java.net.MalformedURLException
import java.net.URLEncoder

internal const val LISTINGS_PAGE_SIZE = 20

internal fun listingsSearchPath(filters: ListingFilters): String {
    val query = mutableListOf("limit=$LISTINGS_PAGE_SIZE", "offset=${filters.offset}")
    filters.searchQuery?.trim()?.takeIf(String::isNotEmpty)?.let { query += "q=${it.urlEncoded()}" }
    filters.transactionType?.let { query += "transaction_type=${it.urlEncoded()}" }
    filters.barangayId?.let { query += "barangay_uuid=${it.urlEncoded()}" }
    filters.landTypeId?.let { query += "land_type_uuid=${it.urlEncoded()}" }
    filters.minPrice?.takeIf(String::isNotBlank)?.let { query += "min_price=${it.urlEncoded()}" }
    filters.maxPrice?.takeIf(String::isNotBlank)?.let { query += "max_price=${it.urlEncoded()}" }
    return "listings?${query.joinToString("&")}"
}

internal fun listingDetailsPath(listingId: String): String = "listings/${listingId.urlEncoded()}"

internal fun compareListingsPath(listingIds: List<String>): String {
    val distinctIds = listingIds.map(String::trim).filter(String::isNotEmpty).distinct()
    require(distinctIds.size in 2..4) { "Provide between two and four distinct listing IDs." }
    val query = distinctIds.joinToString("&") { "listing_uuid=${it.urlEncoded()}" }
    return "listings/compare?$query"
}

internal fun normalizeApiBase(value: String): String {
    val base = value.trim().trimEnd('/')
    if (base.isEmpty()) {
        throw ApiConfigurationException(
            "API address is not configured. Set the Gradle property ironAnchorApiBaseUrl."
        )
    }
    val parsed = try {
        java.net.URL(base)
    } catch (_: MalformedURLException) {
        throw ApiConfigurationException("The configured API address is invalid.")
    }
    if (parsed.host.isBlank() || parsed.userInfo != null || parsed.query != null || parsed.ref != null) {
        throw ApiConfigurationException("The API address must be a host URL without credentials, a query, or a fragment.")
    }
    if (parsed.protocol != "https") {
        throw ApiConfigurationException("Use HTTPS for the API address.")
    }
    val path = parsed.path.trimEnd('/')
    return if (path.endsWith("/api")) base else "$base/api"
}

internal fun apiFailureMessage(statusCode: Int, opCode: String?, message: String?): String {
    val responseMessage = message?.trim().takeUnless { it.isNullOrEmpty() }
        ?: "Request failed with status $statusCode."
    val responseCode = opCode?.trim().takeUnless { it.isNullOrEmpty() }
    return if (responseCode == null) responseMessage else "$responseCode: $responseMessage"
}

private fun String.urlEncoded() = URLEncoder.encode(this, Charsets.UTF_8.name())
