package com.simad.global_search.localization

import android.content.res.Resources
import com.simad.global_search.R
import java.util.Currency

internal fun currencyDisplayName(
    code: String,
    resources: Resources,
): String = when (code) {
    "BTC" -> resources.getString(R.string.currency_bitcoin)
    "ETH" -> resources.getString(R.string.currency_ethereum)
    "SOL" -> resources.getString(R.string.currency_solana)
    "USDT" -> resources.getString(R.string.currency_tether)
    else -> currencyForCode(code)?.getDisplayName(resources.configuration.locales[0]) ?: code
}

internal fun currencyForCode(code: String): Currency? = runCatching { Currency.getInstance(code) }.getOrNull()
