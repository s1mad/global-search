package com.simad.global_search.core.math.conversion

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSnapshot
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

object CurrencyConverter {
    data class Request(
        val amount: String,
        val from: String,
        val to: String,
        val interpretation: String,
    ) {
        internal fun amountTooLarge() = amount.toBigDecimal().exceedsConversionLimit()
    }

    data class Conversion(
        val value: String,
        val request: Request,
        val preciseValue: String = value,
    ) {
        val unit: String get() = request.to
        val interpretation: String get() = request.interpretation
    }

    private val aliases by lazy {
        mutableMapOf<String, List<String>>().apply {
            fun add(
                codes: List<String>,
                names: String,
            ) {
                names.split('|').forEach {
                    put(
                        it,
                        codes,
                    )
                }
            }
            java.util.Currency.getAvailableCurrencies().sortedBy { it.currencyCode }.forEach { currency ->
                val code = currency.currencyCode.lowercase(Locale.ROOT)
                val symbol = currency.getSymbol(Locale.US).lowercase(Locale.ROOT)
                put(code, listOf(currency.currencyCode))
                if (symbol != code && symbol.isNotBlank()) {
                    put(symbol, get(symbol).orEmpty() + currency.currencyCode)
                }
                put(
                    currency.getDisplayName(Locale.ENGLISH).lowercase(Locale.ROOT),
                    listOf(currency.currencyCode),
                )
                put(
                    currency.getDisplayName(Locale.forLanguageTag("ru")).lowercase(Locale.ROOT),
                    listOf(currency.currencyCode),
                )
            }
            add(
                listOf("USD"),
                "usd|us dollar|us dollars|доллар сша|доллары сша|долларов сша|бакс|баксы|баксов",
            )
            add(
                listOf(
                    "USD",
                    "CAD",
                    "AUD",
                    "NZD",
                    "SGD",
                    "HKD",
                ),
                "$|dollar|dollars|доллар|доллары|долларов|доллара|долларах",
            )
            add(
                listOf("EUR"),
                "eur|€|euro|euros|евро",
            )
            add(
                listOf("RUB"),
                "rub|rur|₽|руб|рубль|рубля|рубли|рублей|рублях|rubles|rouble|roubles|ruble",
            )
            add(
                listOf("GBP"),
                "gbp|£|pound|pounds|фунт стерлингов|фунты стерлингов|фунтов стерлингов",
            )
            add(
                listOf(
                    "JPY",
                    "CNY",
                ),
                "¥",
            )
            add(
                listOf("JPY"),
                "jpy|yen|йена|йены|йен|иена|иены|иен",
            )
            add(
                listOf("CNY"),
                "cny|rmb|yuan|юань|юаня|юани|юаней|юанях",
            )
            add(
                listOf("BYN"),
                "byn|белорусский рубль|белорусских рублях|белорусских рублей",
            )
            add(
                listOf("TRY"),
                "try|лира|лиры|лир|lira",
            )
            add(
                listOf("KZT"),
                "kzt|тенге",
            )
            add(
                listOf("CHF"),
                "chf|швейцарский франк|швейцарских франков|франк|франки|франков",
            )
            add(
                listOf("AED"),
                "aed|дирхам|дирхамы|дирхамов",
            )
            add(
                listOf("INR"),
                "inr|рупия|рупии|рупий|rupee|rupees",
            )
            add(listOf("BTC"), "btc|bitcoin|bitcoins|биткоин|биткоина|биткоинов")
            add(listOf("ETH"), "eth|ethereum|ether|эфир|эфира|эфиров|эфириум")
            add(listOf("SOL"), "sol|solana|солана|соланы")
            add(listOf("USDT"), "usdt|tether|тезер|тетер")
            QuickCurrency.entries.forEach { currency ->
                putIfAbsent(currency.symbol.lowercase(Locale.ROOT), listOf(currency.name))
            }
            add(listOf("USD"), "us$")
            add(listOf("CAD"), "ca$|c$")
            add(listOf("AUD"), "a$|au$")
            add(listOf("NZD"), "nz$")
            add(listOf("SGD"), "s$|sg$")
            add(listOf("HKD"), "hk$")
            add(listOf("JPY"), "jp¥")
        }
    }

    private fun resolve(text: String): List<String> {
        val key = text.trim().lowercase(Locale.ROOT).removeSuffix(".").replace(
            Regex("\\s+"),
            " ",
        )
        aliases[key]?.let {
            return it
        }
        if (key.length < 4) return emptyList()
        return aliases
            .filterKeys {
                it.length >= 4 && FuzzyUnits.distance(
                    a = key,
                    b = it,
                ) <= 1
            }.values
            .flatten()
            .distinct()
            .take(6)
    }

    fun quickRequest(
        query: String,
        pair: CurrencyPair,
    ): Request? {
        val text = query.trim()
        if (!ConversionInput.isPlainAmount(text)) return null
        val amount = ConversionInput.numbers(text).singleOrNull()?.value ?: return null
        return Request(
            amount = amount,
            from = pair.from.name,
            to = pair.to.name,
            interpretation = "$amount ${pair.from} → ${pair.to}",
        )
    }

    fun requests(
        query: String,
        preferred: CurrencyPair? = null,
    ): List<Request> {
        if (query.none { it.isDigit() }) return emptyList()
        val split = ConversionInput.split(query)
        val explicit = split
            ?.let { (from, to) ->
                ConversionInput.amountAndUnit(from).map { it to resolve(to) }
            }.orEmpty()
        val parts =
            if (explicit.any { it.second.isNotEmpty() && resolve(it.first.unit).isNotEmpty() }) {
                explicit
            } else {
                ConversionInput.amountAndUnit(query).map { it to emptyList() }
            }
        return parts
            .flatMap { (amount, explicitTargets) ->
                ConversionInput.numbers(amount.expression).flatMap { number ->
                    resolve(amount.unit).flatMap { from ->
                        val targets = if (explicitTargets.isNotEmpty()) {
                            explicitTargets
                        } else if (preferred != null) {
                            listOf(if (from == preferred.from.name) preferred.to.name else preferred.from.name)
                        } else {
                            listOf("RUB", "USD", "EUR")
                        }
                        targets
                            .filter { it != from || explicitTargets.isNotEmpty() }
                            .map { to ->
                                Request(
                                    number.value,
                                    from,
                                    to,
                                    "${number.interpretation.ifEmpty { number.value }} $from → $to",
                                )
                            }
                    }
                }
            }.distinct()
            .take(12)
    }

    fun convert(
        requests: List<Request>,
        snapshot: RateSnapshot,
    ): List<Conversion> = assess(requests, snapshot).results

    internal fun assess(
        requests: List<Request>,
        snapshot: RateSnapshot,
    ): ConversionAssessment<Conversion> {
        var amountTooLarge = false
        val results = requests
            .mapNotNull { request ->
                if (request.amountTooLarge()) {
                    amountTooLarge = true
                    return@mapNotNull null
                }
                val from = snapshot.rates[request.from] ?: return@mapNotNull null
                val to = snapshot.rates[request.to] ?: return@mapNotNull null
                val result = request.amount
                    .toBigDecimal()
                    .multiply(from)
                    .divide(to, MathContext.DECIMAL128)
                if (result.exceedsConversionLimit()) {
                    amountTooLarge = true
                    return@mapNotNull null
                }
                val value = result.setScale(if (QuickCurrency.isCrypto(request.to)) 8 else 4, RoundingMode.HALF_UP)
                Conversion(
                    value = value.stripTrailingZeros().toPlainString(),
                    request = request,
                    preciseValue = result.stripTrailingZeros().toPlainString(),
                )
            }.distinctBy { Triple(it.preciseValue, it.unit, it.interpretation) }
            .take(12)
        return ConversionAssessment(results, amountTooLarge)
    }
}
