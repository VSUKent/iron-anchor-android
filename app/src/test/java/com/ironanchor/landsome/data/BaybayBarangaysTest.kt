package com.ironanchor.landsome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaybayBarangaysTest {
    @Test
    fun officialCatalogHasAll92UniqueBaybayCityBarangays() {
        assertEquals(92, BaybayBarangays.OFFICIAL_NAMES.size)
        val slugs = BaybayBarangays.OFFICIAL_NAMES.map(BaybayBarangays::slugFor)
        assertEquals(92, slugs.distinct().size)
        assertTrue("Guadalupe" in BaybayBarangays.OFFICIAL_NAMES)
        assertTrue("Pangasugan" in BaybayBarangays.OFFICIAL_NAMES)
        assertTrue("Poblacion Zone 23" in BaybayBarangays.OFFICIAL_NAMES)
        assertTrue("Zacarito" in BaybayBarangays.OFFICIAL_NAMES)
    }

    @Test
    fun mergeWithRemotePreservesLiveServerUuidsAndAddsMissingBarangays() {
        val liveGuadalupeUuid = "11111111-1111-4111-8111-000000000001"
        val livePoblacionUuid = "11111111-1111-4111-8111-000000000003"
        val merged = BaybayBarangays.mergeWithRemote(
            listOf(
                CatalogEntry(liveGuadalupeUuid, "Guadalupe"),
                CatalogEntry(livePoblacionUuid, "Poblacion Zone 1"),
            ),
        )

        assertEquals(92, merged.size)
        assertEquals(liveGuadalupeUuid, merged.first { it.name == "Guadalupe" }.id)
        assertEquals(livePoblacionUuid, merged.first { it.name == "Poblacion Zone 1" }.id)
    }
}
