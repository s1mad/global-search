package com.simad.global_search.core.math.calculator

import java.math.MathContext
import java.math.RoundingMode

private val displayNumber = Regex("(?<![\\p{L}\\d_.,])\\d{4,}(?![\\d_])")
private val scientificPrecision = MathContext(6, RoundingMode.HALF_UP)
private const val LONG_CALCULATION_DIGITS = 18

internal fun formatCalculationValue(value: String): String = value.replace(displayNumber) { match ->
    match.value
        .reversed()
        .chunked(3)
        .joinToString(" ")
        .reversed()
}

internal fun scientificCalculationValue(value: String): String? {
    if (value.count(Char::isDigit) < LONG_CALCULATION_DIGITS || 'E' in value || 'e' in value) return null
    val number = value.toBigDecimalOrNull()?.takeIf { it.signum() != 0 } ?: return null
    val rounded = number.round(scientificPrecision).stripTrailingZeros()
    val exponent = rounded.precision() - rounded.scale() - 1
    val mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString()
    val signedExponent = if (exponent >= 0) "+$exponent" else exponent.toString()
    val approximation = if (number.compareTo(rounded) == 0) "" else "≈ "
    return "${approximation}${mantissa}E$signedExponent"
}
