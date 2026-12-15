package com.ironanchor.landsome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ListingApiContractTest {
    @Test
    fun baseUrlGetsApiSuffixExactlyOnce() {
        assertEquals(
            "https://iron-anchor-api.vercel.app/api",
            normalizeApiBase("https://iron-anchor-api.vercel.app/"),
        )
        assertEquals(
            "https://iron-anchor-api.vercel.app/api",
            normalizeApiBase("https://iron-anchor-api.vercel.app/api"),
        )
    }

    @Test
    fun nonHttpsApiBaseIsRejected() {
        assertThrows(ApiConfigurationException::class.java) {
            normalizeApiBase("http://api.example.test")
        }
        assertThrows(ApiConfigurationException::class.java) {
            normalizeApiBase("http://10.0.2.2:5000")
        }
    }

    @Test
    fun apiBaseRejectsUserInfoQueryAndFragment() {
        assertThrows(ApiConfigurationException::class.java) {
            normalizeApiBase("https://user@api.example.test")
        }
        assertThrows(ApiConfigurationException::class.java) {
            normalizeApiBase("https://api.example.test?mode=test")
        }
        assertThrows(ApiConfigurationException::class.java) {
            normalizeApiBase("https://api.example.test#fragment")
        }
    }

    @Test
    fun listingsQueryMapsSupportedFiltersToBackendParameters() {
        val filters = ListingFilters(
            transactionType = "sale",
            barangayId = "123e4567-e89b-12d3-a456-426614174001",
            landTypeId = "123e4567-e89b-12d3-a456-426614174002",
            minPrice = "100000",
            maxPrice = "250000",
            offset = 40,
        )

        assertEquals(
            "listings?limit=20&offset=40&transaction_type=sale" +
                "&barangay_uuid=123e4567-e89b-12d3-a456-426614174001" +
                "&land_type_uuid=123e4567-e89b-12d3-a456-426614174002" +
                "&min_price=100000&max_price=250000",
            listingsSearchPath(filters),
        )
    }

    @Test
    fun listingDetailsUsesTheImplementedUuidRoute() {
        assertEquals(
            "listings/123e4567-e89b-12d3-a456-426614174000",
            listingDetailsPath("123e4567-e89b-12d3-a456-426614174000"),
        )
    }

    @Test
    fun compareListingsRequiresTwoToFourDistinctIds() {
        assertEquals(
            "listings/compare?listing_uuid=123e4567-e89b-12d3-a456-426614174000" +
                "&listing_uuid=123e4567-e89b-12d3-a456-426614174001",
            compareListingsPath(
                listOf(
                    "123e4567-e89b-12d3-a456-426614174000",
                    "123e4567-e89b-12d3-a456-426614174001",
                ),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) {
            compareListingsPath(listOf("123e4567-e89b-12d3-a456-426614174000"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            compareListingsPath(listOf("a", "b", "c", "d", "e"))
        }
    }

    @Test
    fun backendErrorEnvelopePreservesOperationCodeAndMessage() {
        assertEquals(
            "IA-502: The data service is temporarily unavailable.",
            apiFailureMessage(502, "IA-502", "The data service is temporarily unavailable."),
        )
    }

    @Test
    fun backendErrorWithoutFeedbackUsesHttpStatus() {
        assertEquals("Request failed with status 502.", apiFailureMessage(502, null, null))
    }

    @Test
    fun listingsSearchPathEncodesServerSideSearchQuery() {
        val path = listingsSearchPath(ListingFilters(searchQuery = "Coconut Farm", transactionType = "sale"))
        assertEquals("listings?limit=20&offset=0&q=Coconut+Farm&transaction_type=sale", path)
    }
}
