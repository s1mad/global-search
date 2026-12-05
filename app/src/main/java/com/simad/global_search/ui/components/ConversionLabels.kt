package com.simad.global_search.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.localization.currencyDisplayName

@Composable
internal fun currencyDisplayName(code: String): String = currencyDisplayName(code, LocalResources.current)

private val UnitNames = mapOf(
    "m" to R.string.unit_meter,
    "km" to R.string.unit_kilometer,
    "cm" to R.string.unit_centimeter,
    "dm" to R.string.unit_decimeter,
    "mm" to R.string.unit_millimeter,
    "mi" to R.string.unit_mile,
    "ft" to R.string.unit_foot,
    "in" to R.string.unit_inch,
    "kg" to R.string.unit_kilogram,
    "g" to R.string.unit_gram,
    "mg" to R.string.unit_milligram,
    "t" to R.string.unit_tonne,
    "lb" to R.string.unit_pound,
    "oz" to R.string.unit_ounce,
    "°C" to R.string.unit_celsius,
    "°F" to R.string.unit_fahrenheit,
    "K" to R.string.unit_kelvin,
    "L" to R.string.unit_liter,
    "mL" to R.string.unit_milliliter,
    "US gal" to R.string.unit_us_gallon,
    "UK gal" to R.string.unit_uk_gallon,
    "US tsp" to R.string.unit_us_teaspoon,
    "US tbsp" to R.string.unit_us_tablespoon,
    "ha" to R.string.unit_hectare,
    "acre" to R.string.unit_acre,
    "m/s" to R.string.unit_meters_per_second,
    "km/h" to R.string.unit_kilometers_per_hour,
    "mph" to R.string.unit_miles_per_hour,
    "ms" to R.string.unit_millisecond,
    "s" to R.string.unit_second,
    "min" to R.string.unit_minute,
    "h" to R.string.unit_hour,
    "d" to R.string.unit_day,
    "Pa" to R.string.unit_pascal,
    "kPa" to R.string.unit_kilopascal,
    "bar" to R.string.unit_bar,
    "atm" to R.string.unit_atmosphere,
    "B" to R.string.unit_byte,
    "b" to R.string.unit_bit,
    "kB" to R.string.unit_kilobyte,
    "MB" to R.string.unit_megabyte,
    "GB" to R.string.unit_gigabyte,
    "Mb" to R.string.unit_megabit,
    "Gb" to R.string.unit_gigabit,
    "KiB" to R.string.unit_kibibyte,
    "MiB" to R.string.unit_mebibyte,
    "GiB" to R.string.unit_gibibyte,
)

@Composable
internal fun unitDisplayName(symbol: String): String {
    val power = symbol.lastOrNull()
    val plain = if (power == '²' || power == '³') symbol.dropLast(1) else symbol
    val name = UnitNames[plain]?.let { stringResource(it) } ?: return symbol
    return when (power) {
        '²' -> stringResource(R.string.unit_square, name.lowercase())
        '³' -> stringResource(R.string.unit_cubic, name.lowercase())
        else -> name
    }
}
