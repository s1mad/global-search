package com.simad.global_search.core.math.currency

import kotlinx.serialization.Serializable

@Serializable
enum class QuickCurrency(
    val symbol: String,
    val crypto: Boolean = false,
) {
    RUB("₽"),
    USD("$"),
    EUR("€"),
    CNY("CN¥"),
    GBP("£"),
    JPY("¥"),
    CHF("CHF"),
    KZT("₸"),
    BYN("Br"),
    TRY("₺"),
    AED("د.إ"),
    INR("₹"),
    BTC("₿", crypto = true),
    ETH("Ξ", crypto = true),
    SOL("◎", crypto = true),
    USDT("USDT", crypto = true),
    ;

    companion object {
        private val byCode = entries.associateBy { it.name }

        fun isCrypto(code: String) = byCode[code]?.crypto == true

        fun forCode(code: String): QuickCurrency? = byCode[code]
    }
}

@Serializable
data class CurrencyPair(
    val from: QuickCurrency = QuickCurrency.RUB,
    val to: QuickCurrency = QuickCurrency.USD,
) {
    fun reversed() = CurrencyPair(from = to, to = from)

    fun withFrom(currency: QuickCurrency) = if (currency == to) reversed() else copy(from = currency)

    fun withTo(currency: QuickCurrency) = if (currency == from) reversed() else copy(to = currency)
}
