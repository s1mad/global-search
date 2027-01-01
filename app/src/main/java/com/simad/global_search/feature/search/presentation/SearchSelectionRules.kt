package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.conversion.ConversionInput
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.feature.search.engine.SearchSession
import com.simad.global_search.feature.search.engine.searchConfiguration
import com.simad.global_search.feature.search.model.ConversionAction
import com.simad.global_search.feature.search.model.ConversionDetails
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultSelection

internal fun SearchUiState.session() = SearchSession(
    input = input,
    configuration = preferences.searchConfiguration(),
    inputRevision = inputRevision,
)

internal fun resultForKeyboardSelection(
    displayedState: SearchUiState,
    latest: SearchUiState,
    result: SearchResult,
): SearchResult? {
    val currentSource = latest.sources[result.source] ?: return null
    if (displayedState.sources[result.source]?.current != true || displayedState.session() != latest.session() ||
        !currentSource.current
    ) {
        return null
    }
    val current = currentSource.visible?.firstOrNull { it.id == result.id } ?: return null
    if (current.currencyConversion?.matchesQuickPair(latest.preferences.quickCurrencyPair) == false) return null
    return current
}

internal fun actionForSelection(
    selection: SearchResultSelection,
    preferences: SearchPreferences,
): ResultAction? {
    return when (selection.choice) {
        ResultChoice.Default -> {
            val conversion = selection.result.conversion
            if (selection.result.action is ResultAction.Copy && conversion != null) {
                conversion.copyAction(selection.result.action.conversionSide ?: ConversionSide.TO)
            } else {
                selection.result.action.takeUnless { it == ResultAction.None }
            }
        }

        is ResultChoice.CopyConversion -> {
            selection.result.conversion?.copyAction(selection.choice.side)
        }

        ResultChoice.CopyFileLocation -> {
            if (selection.result.source != SearchSource.FILES) return null
            val location = when (selection.result.action) {
                is ResultAction.OpenSharedFile -> selection.result.action.path
                is ResultAction.OpenDocument -> selection.result.action.uri
                else -> return null
            }
            ResultAction.Copy(location)
        }

        ResultChoice.CopyFileExcerpt -> {
            if (selection.result.source != SearchSource.FILES) return null
            ResultAction.Copy(
                selection.result.file
                    ?.excerpt
                    ?.text ?: return null,
            )
        }

        is ResultChoice.CopyContactNumber -> {
            if (selection.result.source != SearchSource.CONTACTS) return null
            val menu = selection.result.action as? ResultAction.ContactMenu
            val number = selection.result.contactNumbers().firstOrNull { it.copyText == selection.choice.number } ?: return null
            ResultAction.CopyContactNumber(text = number.copyText, requiresAccess = menu?.requiresAccess ?: true)
        }

        is ResultChoice.Browser -> {
            val original = selection.result.action as? ResultAction.OpenUrl ?: return null
            ResultAction.OpenUrlInBrowser(url = original.url, packageName = selection.choice.packageName)
        }

        is ResultChoice.Contact -> {
            val menu = selection.result.action as? ResultAction.ContactMenu ?: return null
            if (!preferences.contactActions || selection.choice.number !in menu.numbers || !menu.allows(selection.choice.channel) ||
                (selection.choice.channel.messenger != null && selection.choice.channel.messenger !in preferences.contactMessengers)
            ) {
                return null
            }
            ResultAction.OpenContactChannel(number = selection.choice.number, channel = selection.choice.channel, requiresAccess = menu.requiresAccess)
        }

        is ResultChoice.DialNumber -> {
            val dial = selection.result.action as? ResultAction.Dial ?: return null
            if (selection.choice.number !in dial.numbers) return null
            dial.copy(numbers = listOf(selection.choice.number), showMenu = false)
        }
    }
}

private fun ConversionDetails.copyAction(side: ConversionSide): ResultAction.Copy? = displayedValue(side)
    .copyText
    ?.let { ResultAction.Copy(text = it, conversionSide = side) }

internal fun changeConversion(
    result: SearchResult,
    action: ConversionAction,
    input: SearchInput,
): String? {
    val conversion = result.conversion ?: return null
    val choice = action as? ConversionAction.ChooseUnit
    if (choice != null && choice.unit == conversion[choice.side].unit) return null
    val opposite = choice?.let { if (it.side == ConversionSide.FROM) conversion.to.unit else conversion.from.unit }
    val swap = action == ConversionAction.Swap || (choice != null && choice.unit == opposite)
    val from = if (swap) conversion.to.unit else choice?.unit?.takeIf { choice.side == ConversionSide.FROM } ?: conversion.from.unit
    val to = if (swap) conversion.from.unit else choice?.unit?.takeIf { choice.side == ConversionSide.TO } ?: conversion.to.unit
    if (from == to) return null
    if (conversion.dimension != null && choice != null && choice.unit !in UnitConverter.choices(conversion.dimension)) return null
    if (conversion.dimension == null && (choice != null && QuickCurrency.entries.none { it.name == choice.unit })) return null
    val amount = (if (swap) conversion.displayedValue(ConversionSide.TO).amount ?: conversion.from.amount else conversion.from.amount) ?: return null
    val expression = "${ConversionInput.explicitAmount(amount)} $from in $to"
    return if (input.parsed.source != null) "${input.text.substringBefore(':')}: $expression" else expression
}
