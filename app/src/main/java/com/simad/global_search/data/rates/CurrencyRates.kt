package com.simad.global_search.data.rates

import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSnapshot
import com.simad.global_search.core.math.currency.RateSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.xml.sax.SAXException
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

object CurrencyRates {
    fun parse(
        bytes: ByteArray,
        source: RateSource,
        fetchedOn: LocalDate? = null,
    ): RateSnapshot? = if (source == RateSource.COINBASE) {
        fetchedOn?.let { parseCoinbase(bytes, it) }
    } else {
        parseBankRates(bytes, source)
    }

    private fun parseCoinbase(
        bytes: ByteArray,
        date: LocalDate,
    ): RateSnapshot? = runCatching {
        require(bytes.size <= 262144)
        val data = Json
            .parseToJsonElement(bytes.decodeToString())
            .jsonObject
            .getValue("data")
            .jsonObject
        require(data.getValue("currency").jsonPrimitive.content == "USD")
        val supported = QuickCurrency.entries.map { it.name }.toSet()
        val rates = data
            .getValue("rates")
            .jsonObject
            .filterKeys { it in supported }
            .mapValues { (_, quote) ->
                val perDollar = quote.jsonPrimitive.content.toBigDecimal()
                require(perDollar.signum() > 0 && perDollar.precision() <= 64 && perDollar.scale() in -64..64)
                BigDecimal.ONE.divide(perDollar, MathContext.DECIMAL64)
            } + ("USD" to BigDecimal.ONE)
        require(rates.keys.any(QuickCurrency::isCrypto))
        RateSnapshot(source = RateSource.COINBASE, date = date, rates = rates)
    }.getOrNull()

    private fun parseBankRates(
        bytes: ByteArray,
        source: RateSource,
    ): RateSnapshot? = try {
        require(bytes.size <= 262144)
        val safety = bytes.toString(Charsets.ISO_8859_1).uppercase(Locale.ROOT)
        require("<!DOCTYPE" !in safety && "<!ENTITY" !in safety)
        val builder = DocumentBuilderFactory
            .newInstance()
            .apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
            }.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw SAXException() }
        val root = builder.parse(bytes.inputStream()).documentElement
        val rates = mutableMapOf<String, BigDecimal>()
        val date: LocalDate
        if (source == RateSource.CBR) {
            require(root.tagName == "ValCurs")
            date = LocalDate.parse(
                root.getAttribute("Date"),
                DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            )
            rates["RUB"] = BigDecimal.ONE
            val entries = root.getElementsByTagName("Valute")
            for (index in 0 until entries.length) {
                val entry = entries.item(index) as org.w3c.dom.Element

                fun text(name: String) = entry
                    .getElementsByTagName(name)
                    .item(0)
                    ?.textContent
                    ?.trim()
                    ?: throw IllegalArgumentException()
                val code = text("CharCode")
                val nominal = text("Nominal").toBigDecimal()
                val value = text("Value")
                    .replace(
                        ',',
                        '.',
                    ).toBigDecimal()
                require(
                    code.matches(Regex("[A-Z]{3}")) && nominal.signum() > 0 &&
                        value.signum() > 0,
                )
                rates[code] = value.divide(
                    nominal,
                    MathContext.DECIMAL64,
                )
            }
        } else if (root.localName == "GenericData") {
            val series = root.getElementsByTagNameNS(
                "*",
                "Series",
            )
            val observations = mutableListOf<Triple<LocalDate, String, BigDecimal>>()
            for (index in 0 until series.length) {
                val entry = series.item(index) as org.w3c.dom.Element
                val values = entry.getElementsByTagNameNS(
                    "*",
                    "Value",
                )
                val keys = (0 until values.length).associate { position ->
                    val value = values.item(position) as org.w3c.dom.Element
                    value.getAttribute("id") to value.getAttribute("value")
                }
                require(
                    keys["CURRENCY_DENOM"] == "EUR" &&
                        keys["FREQ"] == "D" &&
                        keys["EXR_TYPE"] == "SP00" &&
                        keys["EXR_SUFFIX"] == "A",
                )
                val code = requireNotNull(keys["CURRENCY"])
                val dimension = entry
                    .getElementsByTagNameNS(
                        "*",
                        "ObsDimension",
                    ).item(0) as org.w3c.dom.Element
                val observation = entry
                    .getElementsByTagNameNS(
                        "*",
                        "ObsValue",
                    ).item(0) as org.w3c.dom.Element
                val day = LocalDate.parse(dimension.getAttribute("value"))
                val value = observation.getAttribute("value").toBigDecimal()
                require(code.matches(Regex("[A-Z]{3}")) && value.signum() > 0)
                observations += Triple(
                    day,
                    code,
                    value,
                )
            }
            date = observations.maxOf { it.first }
            rates["EUR"] = BigDecimal.ONE
            observations
                .filter { it.first == date }
                .forEach { (_, code, value) ->
                    rates[code] = BigDecimal.ONE.divide(
                        value,
                        MathContext.DECIMAL64,
                    )
                }
        } else {
            val entries = root.getElementsByTagNameNS(
                "*",
                "Cube",
            )
            var dateText: String? = null
            rates["EUR"] = BigDecimal.ONE
            for (index in 0 until entries.length) {
                val entry = entries.item(index) as org.w3c.dom.Element
                if (entry.hasAttribute("time")) dateText = entry.getAttribute("time")
                if (entry.hasAttribute("currency")) {
                    val code = entry.getAttribute("currency")
                    val value = entry.getAttribute("rate").toBigDecimal()
                    require(code.matches(Regex("[A-Z]{3}")) && value.signum() > 0)
                    rates[code] = BigDecimal.ONE.divide(
                        value,
                        MathContext.DECIMAL64,
                    )
                }
            }
            date = LocalDate.parse(requireNotNull(dateText))
        }
        require(
            rates.size in 2..200 &&
                rates.values.all { it.precision() <= 32 && it.scale() in -32..32 },
        )
        RateSnapshot(
            source = source,
            date = date,
            rates = rates,
        )
    } catch (_: Exception) {
        null
    }
}
