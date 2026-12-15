package com.ironanchor.landsome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLinkValidatorTest {
    @Test
    fun blankAndNullInputsAreAcceptedAsOptional() {
        val blank = MapLinkValidator.validate("   ")
        assertTrue(blank is MapLinkValidationResult.Valid)
        assertNull((blank as MapLinkValidationResult.Valid).normalizedUrl)

        val nullResult = MapLinkValidator.validate(null)
        assertTrue(nullResult is MapLinkValidationResult.Valid)
        assertNull((nullResult as MapLinkValidationResult.Valid).normalizedUrl)
    }

    @Test
    fun trustedHttpsMapProviderUrlsAreAccepted() {
        val allowed = listOf(
            "https://maps.app.goo.gl/abc123XYZ",
            "https://maps.google.com/?q=10.6789,124.8012",
            "https://www.google.com/maps/place/Baybay+City",
            "https://google.com.ph/maps/@10.6789,124.8012,16z",
            "https://goo.gl/maps/examplePin",
            "https://www.openstreetmap.org/?mlat=10.6789&mlon=124.8012#map=16/10.6789/124.8012",
            "https://maps.apple.com/?ll=10.6789,124.8012",
            "https://waze.com/ul?ll=10.6789,124.8012&navigate=yes",
        )
        allowed.forEach { url ->
            val result = MapLinkValidator.validate("  $url  ")
            assertTrue("Expected valid for $url", result is MapLinkValidationResult.Valid)
            assertEquals(url, (result as MapLinkValidationResult.Valid).normalizedUrl)
        }
    }

    @Test
    fun nonHttpsNonMapOrMalformedUrlsAreRejected() {
        val rejected = listOf(
            "http://maps.google.com/?q=10.6789,124.8012",
            "javascript:alert(1)",
            "https://evil.example.com/maps/baybay",
            "https://www.google.com/search?q=baybay",
            "https://maps.app.goo.gl/has space",
            "not a url",
            "https://maps.google.com/?q=" + "a".repeat(2050),
        )
        rejected.forEach { url ->
            val result = MapLinkValidator.validate(url)
            assertTrue("Expected invalid for $url", result is MapLinkValidationResult.Invalid)
        }
    }
}
