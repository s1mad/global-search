package com.simad.global_search.core.math.currency

import kotlinx.serialization.Serializable

@Serializable
enum class RateSource(
    val url: String,
) {
    CBR(
        "https://www.cbr.ru/scripts/XML_daily.asp",
    ),
    ECB(
        "https://data-api.ecb.europa.eu/service/data/EXR/D..EUR.SP00.A?lastNObservations=1&detail=dataonly",
    ),
    COINBASE(
        "https://api.coinbase.com/v2/exchange-rates?currency=USD",
    ),
    ;

    companion object {
        val fiatSources = listOf(CBR, ECB)
    }
}
