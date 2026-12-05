package com.simad.global_search

import com.simad.global_search.core.math.conversion.CurrencyConverter
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.conversion.formatConversionResult
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.RateSnapshot
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.toSearchResult
import com.simad.global_search.feature.search.presentation.SearchConversionCard
import com.simad.global_search.feature.search.presentation.conversionCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ConversionPresentationTest {
    @Test
    fun trailingDecimalSeparatorsKeepTheWholeAmount() {
        assertEquals("1000", CurrencyConverter.requests("1000. RUB in USD").single().amount)
        assertEquals("1000", CurrencyConverter.requests("1000, RUB").first().amount)
        assertEquals("1000", CurrencyConverter.quickRequest("1000,", CurrencyPair())?.amount)
        assertEquals("1", UnitConverter.convert("1000. m in km")?.preciseValue)
    }

    @Test
    fun conversionLimitIsDistinguishedFromMissingRates() {
        val rates = RateSnapshot(
            source = RateSource.CBR,
            date = LocalDate.of(2026, 12, 3),
            rates = mapOf("USD" to "100".toBigDecimal(), "RUB" to "1".toBigDecimal()),
        )
        val huge = "9".repeat(130)
        assertTrue(CurrencyConverter.quickRequest(huge, CurrencyPair())!!.amountTooLarge())
        val oversizedInput = CurrencyConverter.requests("$huge USD in EUR")
        val oversizedResult = CurrencyConverter.requests("1000000000000000 USD in RUB")
        val missingRate = CurrencyConverter.requests("100 USD in EUR")
        assertTrue(CurrencyConverter.assess(oversizedInput, rates).amountTooLarge)
        assertTrue(CurrencyConverter.assess(oversizedResult, rates).amountTooLarge)
        assertFalse(CurrencyConverter.assess(missingRate, rates).amountTooLarge)
        assertEquals(emptyList<Any>(), CurrencyConverter.convert(missingRate, rates))
        assertTrue(UnitConverter.assess("$huge cm in m").amountTooLarge)
        assertTrue(UnitConverter.assess("1000000000000000 m in cm").amountTooLarge)
    }

    @Test
    fun unitResultsUseTheShortenedAmountForDisplayAndCopy() {
        val conversion = UnitConverter.convert("1234567.875654321 cm in m")!!
        val result = conversion.toSearchResult(id = "unit", expression = "")
        val card = result.conversionCard(emptySet(), copied = null) as SearchConversionCard

        assertEquals("1 234 567.875654321", card.from.amount)
        assertEquals("12 345.68", card.to.amount)
        assertEquals("12345.68 m", result.title)
        assertEquals("12345.68 m", (result.action as ResultAction.Copy).text)
        assertEquals("12345.67875654321", result.conversion?.to?.amount)
        assertEquals("0", UnitConverter.convert("32 °F in °C")?.preciseValue)
    }

    @Test
    fun tinyCurrencyAndUnitResultsKeepTwoSignificantDigitsAndNeverRoundToZero() {
        val rates = RateSnapshot(
            source = RateSource.COINBASE,
            date = LocalDate.of(2026, 12, 3),
            rates = mapOf("USD" to "1".toBigDecimal(), "BTC" to "100000".toBigDecimal()),
        )
        val request = CurrencyConverter.requests("0.000123456 USD in BTC").single()
        val amount = CurrencyConverter.convert(listOf(request), rates).single().preciseValue
        val unitAmount = UnitConverter.convert("1 mm³ in km³")!!.preciseValue

        assertEquals("0.00000000123456", amount)
        assertEquals("0.0000000012", formatConversionResult(amount))
        assertEquals("1E-18", formatConversionResult(unitAmount))
        assertEquals("-0.0012", formatConversionResult("-0.00123456"))
        assertEquals("12.35", formatConversionResult("12.345"))
        assertEquals("12", formatConversionResult("12.004"))
        assertEquals("0", formatConversionResult("0"))
    }
}
