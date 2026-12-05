package com.simad.global_search.localization

import androidx.annotation.StringRes
import com.simad.global_search.R
import com.simad.global_search.core.math.currency.RateSource

@get:StringRes
internal val RateSource.rateSourceShortLabel: Int
    get() = when (this) {
        RateSource.CBR -> R.string.exchange_rate_source_cbr_short
        RateSource.ECB -> R.string.exchange_rate_source_ecb_short
        RateSource.COINBASE -> R.string.exchange_rate_source_coinbase_short
    }
