package com.ironanchor.landsome.ui.listings

internal sealed interface PriceRangeValidation {
    data class Valid(val minimum: String?, val maximum: String?) : PriceRangeValidation
    data object Invalid : PriceRangeValidation
}

internal fun validatePriceRange(minimum: String, maximum: String): PriceRangeValidation {
    val normalizedMinimum = minimum.trim().takeIf(String::isNotEmpty)
    val normalizedMaximum = maximum.trim().takeIf(String::isNotEmpty)
    val minimumValue = normalizedMinimum?.toDoubleOrNull()
    val maximumValue = normalizedMaximum?.toDoubleOrNull()

    if (normalizedMinimum != null && (minimumValue == null || !minimumValue.isFinite() || minimumValue < 0)) {
        return PriceRangeValidation.Invalid
    }
    if (normalizedMaximum != null && (maximumValue == null || !maximumValue.isFinite() || maximumValue < 0)) {
        return PriceRangeValidation.Invalid
    }
    if (minimumValue != null && maximumValue != null && minimumValue > maximumValue) {
        return PriceRangeValidation.Invalid
    }

    return PriceRangeValidation.Valid(normalizedMinimum, normalizedMaximum)
}
