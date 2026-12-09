package com.ironanchor.landsome.ui.listings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PriceRangeValidationTest {
    @Test
    fun blankBoundsBecomeNoPriceFilter() {
        assertEquals(PriceRangeValidation.Valid(null, null), validatePriceRange("", "  "))
    }

    @Test
    fun validBoundsAreTrimmedForApiFilters() {
        assertEquals(PriceRangeValidation.Valid("100", "250"), validatePriceRange(" 100 ", "250 "))
    }

    @Test
    fun negativePriceIsRejected() {
        assertSame(PriceRangeValidation.Invalid, validatePriceRange("-1", "250"))
    }

    @Test
    fun malformedAndNonFinitePricesAreRejected() {
        assertSame(PriceRangeValidation.Invalid, validatePriceRange("one hundred", "250"))
        assertSame(PriceRangeValidation.Invalid, validatePriceRange("NaN", "250"))
    }

    @Test
    fun minimumAboveMaximumIsRejected() {
        assertSame(PriceRangeValidation.Invalid, validatePriceRange("251", "250"))
    }
}
