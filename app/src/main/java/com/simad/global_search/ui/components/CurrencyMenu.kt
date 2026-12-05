package com.simad.global_search.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.ui.AnimatedText

@Composable
internal fun rememberCurrencyMenu(
    current: String,
    onChange: (QuickCurrency) -> Unit,
    suggestions: Set<QuickCurrency> = QuickCurrency.entries.toSet(),
): () -> Unit {
    var expanded by remember { mutableStateOf(false) }
    ContextMenuDialog(
        expanded = expanded,
        title = stringResource(R.string.conversion_choose_currency),
        onDismiss = { expanded = false },
        titleLeading = {
            ContextMenuTitleIcon {
                Icon(painter = painterResource(R.drawable.symbol_swap_horiz), contentDescription = null)
            }
        },
        options = if (expanded) {
            QuickCurrency.entries.filter { it in suggestions }.map { currency ->
                ContextMenuOption(
                    title = stringResource(R.string.currency_menu_row, currency.name, currencyDisplayName(currency.name)),
                    selected = currency.name == current,
                    leadingIcon = { CurrencyMenuSymbol(currency = currency) },
                    onClick = { if (currency.name != current) onChange(currency) },
                )
            }
        } else {
            emptyList()
        },
    )
    return { expanded = suggestions.isNotEmpty() }
}

@Composable
private fun CurrencyMenuSymbol(currency: QuickCurrency) {
    AnimatedText(text = currency.symbol, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}
