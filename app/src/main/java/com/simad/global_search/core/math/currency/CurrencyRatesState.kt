package com.simad.global_search.core.math.currency

import java.math.BigDecimal
import java.time.LocalDate

data class CurrencyRatesState(
    val snapshot: RateSnapshot?,
    val cached: Boolean,
)

data class RateSnapshot(
    val source: RateSource,
    val date: LocalDate,
    val rates: Map<String, BigDecimal>,
)
