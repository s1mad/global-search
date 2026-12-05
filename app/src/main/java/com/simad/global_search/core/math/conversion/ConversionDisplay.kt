package com.simad.global_search.core.math.conversion

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private val hundredth = BigDecimal("0.01")
private val smallAmountPrecision = MathContext(2, RoundingMode.HALF_UP)
private val conversionLimit = BigDecimal("1000000000000000")

internal data class ConversionAssessment<T>(
    val results: List<T>,
    val amountTooLarge: Boolean = false,
)

internal fun BigDecimal.exceedsConversionLimit(): Boolean = abs() > conversionLimit

internal fun formatConversionResult(amount: String): String {
    val value = amount.toBigDecimalOrNull() ?: return amount
    val rounded = if (value.abs() < hundredth) {
        value.round(smallAmountPrecision)
    } else {
        value.setScale(2, RoundingMode.HALF_UP)
    }.stripTrailingZeros()
    return if (rounded.scale() > 12) rounded.toString() else rounded.toPlainString()
}
