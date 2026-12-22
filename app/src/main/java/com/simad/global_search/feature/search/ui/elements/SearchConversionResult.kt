package com.simad.global_search.feature.search.ui.elements

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.feature.search.model.ConversionAction
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.presentation.SearchConversionCard
import com.simad.global_search.feature.search.presentation.SearchConversionCell
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.ContextMenuTitleIcon
import com.simad.global_search.ui.components.currencyDisplayName
import com.simad.global_search.ui.components.unitDisplayName

@Composable
internal fun SearchConversionResult(
    card: SearchConversionCard,
    selected: Boolean,
    onAction: (ResultChoice) -> Unit,
    onConversion: (ConversionAction) -> Unit,
) {
    var picker by remember(card.units) { mutableStateOf<ConversionSide?>(null) }
    val status = card.status
    ConversionSearchElement(
        from = card.from.display(
            side = ConversionSide.FROM,
            isCurrency = card.currency,
            loading = false,
            onAction = onAction,
            onChoose = if (card.units.isNotEmpty()) ({ picker = ConversionSide.FROM }) else null,
        ),
        to = card.to.display(
            side = ConversionSide.TO,
            isCurrency = card.currency,
            loading = status?.loading == true,
            onAction = onAction,
            onChoose = if (card.units.isNotEmpty()) ({ picker = ConversionSide.TO }) else null,
        ),
        status = status,
        selected = selected,
        swapDescription = stringResource(if (card.currency) R.string.swap_currencies else R.string.swap_units),
        onSwap = if (card.canSwap) ({ onConversion(ConversionAction.Swap) }) else null,
    )

    val side = picker
    val unit = when (side) {
        ConversionSide.FROM -> card.from.unit
        ConversionSide.TO -> card.to.unit
        null -> null
    }
    ContextMenuDialog(
        expanded = side != null,
        title = stringResource(if (card.currency) R.string.conversion_choose_currency else R.string.conversion_choose_unit),
        onDismiss = { picker = null },
        titleLeading = {
            ContextMenuTitleIcon { AppSymbol(painter = painterResource(R.drawable.symbol_swap_horiz), contentDescription = null) }
        },
        options = if (side == null) {
            emptyList()
        } else {
            card.units.map { option ->
                ContextMenuOption(
                    title = if (card.currency) {
                        stringResource(R.string.currency_menu_row, option.unit, currencyDisplayName(option.unit))
                    } else {
                        unitDisplayName(option.unit)
                    },
                    selected = option.unit == unit,
                    leadingIcon = { AnimatedText(text = option.symbol, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    onClick = { onConversion(ConversionAction.ChooseUnit(side, option.unit)) },
                )
            }
        },
    )
}

@Composable
private fun SearchConversionCell.display(
    side: ConversionSide,
    isCurrency: Boolean,
    loading: Boolean,
    onAction: (ResultChoice) -> Unit,
    onChoose: (() -> Unit)?,
): ConversionCellDisplay {
    val from = side == ConversionSide.FROM
    return ConversionCellDisplay(
        amount = amount ?: stringResource(if (loading) R.string.conversion_amount_loading else R.string.conversion_amount_unavailable),
        unit = unit,
        unitName = if (isCurrency) currencyDisplayName(unit) else unitDisplayName(unit),
        unitDescription = stringResource(if (from) R.string.conversion_input_unit else R.string.conversion_output_unit, unit),
        copyDescription = copy?.let { stringResource(if (from) R.string.copy_conversion_input else R.string.copy_result) },
        copySequence = copySequence,
        onChoose = onChoose,
        onCopy = copy?.let { { onAction(it) } },
    )
}
