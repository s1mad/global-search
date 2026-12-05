package com.simad.global_search

import com.simad.global_search.core.math.conversion.CurrencyConverter
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.data.rates.CurrencyRates
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class FlexibleConversionTest {
    @Test
    fun acceptsCurrencySymbolsAndTheGreaterThanSeparator() {
        for (query in listOf("200 $ > €", "$200>€", "200$>€")) {
            val requests = CurrencyConverter.requests(query)
            assertTrue(query, requests.any { it.amount == "200" && it.from == "USD" && it.to == "EUR" })
            assertTrue(query, requests.any { it.from == "CAD" })
        }
        assertEquals("INR", CurrencyConverter.requests("₹200 > ₽").single().from)
        assertEquals("RUB", CurrencyConverter.requests("200₺>₽").single().to)
        assertEquals("BTC", CurrencyConverter.requests("₿0.5>USD").single().from)
        assertEquals("CNY", CurrencyConverter.requests("10 CN¥ > EUR").single().from)
        assertEquals("AUD", CurrencyConverter.requests("200 A$ > €").single().from)
        assertEquals("BRL", CurrencyConverter.requests("R$200 > €").single().from)
        assertEquals("-200", CurrencyConverter.requests("€−200 > RUB").single().amount)
        assertEquals("0.2", UnitConverter.convert("20 cm > m")?.value)
    }

    @Test
    fun usesConfiguredCurrenciesWhenOnlyOneSideIsGiven() {
        val pair = CurrencyPair(from = QuickCurrency.EUR, to = QuickCurrency.BTC)
        assertEquals("100000", CurrencyConverter.quickRequest("100 000", pair)?.amount)
        assertEquals("BTC", CurrencyConverter.quickRequest("100_000", pair)?.to)
        assertEquals("EUR", CurrencyConverter.requests("100 USD", preferred = pair).single().to)
        assertEquals("BTC", CurrencyConverter.requests("100 EUR", preferred = pair).single().to)
        assertEquals("ETH", CurrencyConverter.requests("0,5 биткоина в эфир", preferred = pair).single().to)
        assertTrue(CurrencyConverter.requests("100 USD to unknown", preferred = pair).isEmpty())
    }

    @Test
    fun convertsCoinbaseQuotesInBothDirectionsAndPreservesCryptoPrecision() {
        val date = java.time.LocalDate.parse("2026-11-25")
        val rates = CurrencyRates.parse(
            bytes = """{"data":{"currency":"USD","rates":{"BTC":"0.00001","ETH":"0.0005","RUB":"90"}}}""".encodeToByteArray(),
            source = RateSource.COINBASE,
            fetchedOn = date,
        )!!
        assertEquals(date, rates.date)
        assertEquals("0.0000001", CurrencyConverter.convert(CurrencyConverter.requests("0.01 USD in BTC"), rates).single().value)
        assertEquals("9000000", CurrencyConverter.convert(CurrencyConverter.requests("1 BTC in RUB"), rates).single().value)
    }

    @Test
    fun acceptsProgrammingExponentInSquareAndCubicUnits() {
        assertTrue(
            UnitConverter.convertAll("200 м**2 в см**2").any {
                it.value == "2000000" && it.unit == "cm²"
            },
        )
        assertTrue(
            UnitConverter.convertAll("1,5см**2вмм**2").any {
                it.value == "150" && it.unit == "mm²"
            },
        )
        assertTrue(
            UnitConverter.convertAll("0.5 cm**3 in mm**3").any {
                it.value == "500" && it.unit == "mm³"
            },
        )
    }

    @Test
    fun quickCurrencyUsesOnlyTheSelectedDirectionForUnambiguousPlainNumbers() {
        val pair = CurrencyPair()
        val forward = CurrencyConverter.quickRequest(" 120,5 ", pair)!!
        assertEquals("120.5", forward.amount)
        assertEquals("RUB", forward.from)
        assertEquals("USD", forward.to)
        val reverse = CurrencyConverter.quickRequest("120", pair.reversed())!!
        assertEquals("USD", reverse.from)
        assertEquals("RUB", reverse.to)
        assertNull(CurrencyConverter.quickRequest("1,234", pair))
        assertNull(CurrencyConverter.quickRequest("100 USD", pair))
        assertNull(CurrencyConverter.quickRequest("20*3", pair))
    }

    @Test
    fun grammaticalCasesCompactFormsAndExpressions() {
        listOf(
            "20 см в метрах",
            "20 см в метр",
            "20 сантиметров в метры",
            "20cm in meters",
            "20cm→m",
            "20смвметрах",
            "20 cm m",
            "(10+10) cm to m",
        ).forEach {
            assertEquals(
                it,
                "0.2",
                UnitConverter.convert(it)?.value,
            )
        }
        assertEquals(
            "1.5",
            UnitConverter.convert("1 500 мм в метрах")?.value,
        )
        assertEquals(
            "0.015",
            UnitConverter.convert("1,5 см в метрах")?.value,
        )
        assertEquals(
            "0.2",
            UnitConverter.convert("20 см в метар")?.value,
        )
        assertNull(UnitConverter.convert("20 см в котах"))
        assertNull(UnitConverter.convert("20 см в кг"))
    }

    @Test
    fun squareUnitsUseAreaScaleAcrossPowerNotations() {
        listOf(
            "200 м2 в см2",
            "200 м² в см²",
            "200 м^2 в см^2",
            "200 m2 to cm2",
            "200m²→cm²",
            "200м2всм2",
            "200m^2tocm^2",
            "200 м ² в см ²",
        ).forEach {
            val result = UnitConverter.convert(it)
            assertEquals(
                it,
                "2000000",
                result?.value,
            )
            assertEquals(
                it,
                "cm²",
                result?.unit,
            )
        }
        assertEquals(
            "0.0001",
            UnitConverter.convert("1 см2 в м2")?.value,
        )
        assertEquals(
            "1000000",
            UnitConverter.convert("1 м2 в мм2")?.value,
        )
        assertEquals(
            "100",
            UnitConverter.convert("1 см2 в мм2")?.value,
        )
        assertEquals(
            "1000",
            UnitConverter.convert("1 м^3 в л")?.value,
        )
        assertNull(UnitConverter.convert("200 м2 в см"))
    }

    @Test
    fun ambiguityShowsBothMeasuresWithoutInventingCompatibility() {
        val gallons = UnitConverter.convertAll("1 gallon in l")
        assertEquals(
            setOf(
                "3.78541178",
                "4.54609",
            ),
            gallons.map { it.value }.toSet(),
        )
        assertTrue(gallons.all { it.interpretation.isNotEmpty() })
        assertEquals(
            "1000",
            UnitConverter.convert("1 GB in MB")?.value,
        )
        assertEquals(
            "1024",
            UnitConverter.convert("1 GiB in MiB")?.value,
        )
        assertEquals(
            "8",
            UnitConverter.convert("1 B to b")?.value,
        )
        assertEquals(
            "0.125",
            UnitConverter.convert("1 Mb to MB")?.value,
        )
        assertEquals(
            2,
            UnitConverter.convertAll("1 mb to B").size,
        )
        assertEquals(
            2,
            UnitConverter.convertAll("1,234 m to cm").size,
        )
    }

    private val cbr =
        """<ValCurs Date="04.10.2026"><Valute><CharCode>USD</CharCode><Nominal>1</Nominal><Value>100,0000</Value></Valute><Valute><CharCode>EUR</CharCode><Nominal>1</Nominal><Value>125,0000</Value></Valute><Valute><CharCode>JPY</CharCode><Nominal>100</Nominal><Value>50,0000</Value></Valute><Valute><CharCode>CAD</CharCode><Nominal>1</Nominal><Value>50,0000</Value></Valute></ValCurs>"""

    @Test
    fun referenceRatesRespectNominalAndCrossConversion() {
        val rates = CurrencyRates.parse(
            cbr.toByteArray(),
            RateSource.CBR,
        )!!
        assertEquals(
            LocalDate.of(
                2026,
                10,
                4,
            ),
            rates.date,
        )
        assertEquals(
            "80",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 USD в EUR"),
                    rates,
                ).single()
                .value,
        )
        assertEquals(
            "50",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 JPY in RUB"),
                    rates,
                ).single()
                .value,
        )
        assertEquals(
            "2000",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("USD 20 в рублях"),
                    rates,
                ).single()
                .value,
        )
        assertEquals(
            "2000",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("(10+10) usd -> ₽"),
                    rates,
                ).single()
                .value,
        )
        assertEquals(
            2,
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("$20 в рублях"),
                    rates,
                ).size,
        )
        assertEquals(
            2,
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 USD"),
                    rates,
                ).size,
        )
        assertTrue(CurrencyConverter.requests("100 евро в доллары").size > 1)
        assertEquals(
            "RUB",
            CurrencyConverter.requests("100 доллра сша в рублях").single().to,
        )
        assertTrue(CurrencyConverter.requests("camera").isEmpty())
    }

    @Test
    fun ecbUsesEuroBaseAndMissingCurrenciesStayUnavailable() {
        val xml =
            """<gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref"><Cube><Cube time="2026-10-02"><Cube currency="USD" rate="1.25"/><Cube currency="JPY" rate="125"/></Cube></Cube></gesmes:Envelope>"""
        val rates = CurrencyRates.parse(
            xml.toByteArray(),
            RateSource.ECB,
        )!!
        assertEquals(
            "80",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 USD to EUR"),
                    rates,
                ).single()
                .value,
        )
        assertTrue(
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 USD to RUB"),
                    rates,
                ).isEmpty(),
        )
    }

    @Test
    fun ecbApiExcludesOldSeriesAndKeepsOneReferenceDate() {
        fun series(
            currency: String,
            date: String,
            value: String,
        ) = """<g:Series><g:SeriesKey><g:Value id="FREQ" value="D"/><g:Value id="CURRENCY" value="$currency"/><g:Value id="CURRENCY_DENOM" value="EUR"/><g:Value id="EXR_TYPE" value="SP00"/><g:Value id="EXR_SUFFIX" value="A"/></g:SeriesKey><g:Obs><g:ObsDimension value="$date"/><g:ObsValue value="$value"/></g:Obs></g:Series>"""
        val xml =
            """<m:GenericData xmlns:m="http://www.sdmx.org/resources/sdmxml/schemas/v2_1/message" xmlns:g="http://www.sdmx.org/resources/sdmxml/schemas/v2_1/data/generic"><m:DataSet>${series(
                "USD",
                "2026-10-02",
                "1.25",
            )}${series(
                "RUB",
                "2022-03-01",
                "100",
            )}</m:DataSet></m:GenericData>"""
        val rates = CurrencyRates.parse(
            xml.toByteArray(),
            RateSource.ECB,
        )!!
        assertEquals(
            LocalDate.of(
                2026,
                10,
                2,
            ),
            rates.date,
        )
        assertFalse("RUB" in rates.rates)
        assertEquals(
            "80",
            CurrencyConverter
                .convert(
                    CurrencyConverter.requests("100 USD to EUR"),
                    rates,
                ).single()
                .value,
        )
    }

    @Test
    fun invalidRatesAndExternalEntitiesAreRejected() {
        assertNull(
            CurrencyRates.parse(
                cbr
                    .replace(
                        "100,0000",
                        "-1",
                    ).toByteArray(),
                RateSource.CBR,
            ),
        )
        assertNull(
            CurrencyRates.parse(
                "<!DOCTYPE x [<!ENTITY a SYSTEM 'https://example.com'>]><ValCurs/>".toByteArray(),
                RateSource.CBR,
            ),
        )
        assertNull(
            CurrencyRates.parse(
                ByteArray(262145),
                RateSource.CBR,
            ),
        )
        assertNull(
            CurrencyRates.parse(
                "<ValCurs/>".toByteArray(),
                RateSource.CBR,
            ),
        )
    }
}
