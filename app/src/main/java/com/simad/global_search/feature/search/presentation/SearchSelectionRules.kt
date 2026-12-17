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
    val source = result.source
    val currentSource = latest.sources[source] ?: return null
    if (displayedState.sources[source]?.current != true || displayedState.session() != latest.session() ||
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
    val (result, choice) = selection
    return when (choice) {
        ResultChoice.Default -> {
            val action = result.action
            val conversion = result.conversion
            if (action is ResultAction.Copy && conversion != null) {
                conversion.copyAction(action.conversionSide ?: ConversionSide.TO)
            } else {
                action.takeUnless { it == ResultAction.None }
            }
        }

        is ResultChoice.CopyConversion -> {
            result.conversion?.copyAction(choice.side)
        }

        ResultChoice.CopyFileLocation -> {
            if (result.source != SearchSource.FILES) return null
            val location = when (val file = result.action) {
                is ResultAction.OpenSharedFile -> file.path
                is ResultAction.OpenDocument -> file.uri
                else -> return null
            }
            ResultAction.Copy(location)
        }

        ResultChoice.CopyFileExcerpt -> {
            if (result.source != SearchSource.FILES) return null
            ResultAction.Copy(result.fileExcerpt ?: return null)
        }

        is ResultChoice.CopyContactNumber -> {
            if (result.source != SearchSource.CONTACTS) return null
            val menu = result.action as? ResultAction.ContactMenu
            val numbers = result.contactNumbers()
            val number = numbers.firstOrNull { it.copyText == choice.number } ?: return null
            ResultAction.CopyContactNumber(text = number.copyText, requiresAccess = menu?.requiresAccess ?: true)
        }

        is ResultChoice.Browser -> {
            val original = result.action as? ResultAction.OpenUrl ?: return null
            ResultAction.OpenUrlInBrowser(url = original.url, packageName = choice.packageName)
        }

        is ResultChoice.Contact -> {
            val menu = result.action as? ResultAction.ContactMenu ?: return null
            val messenger = choice.channel.messenger
            if (!preferences.contactActions || choice.number !in menu.numbers || !menu.allows(choice.channel) ||
                (messenger != null && messenger !in preferences.contactMessengers)
            ) {
                return null
            }
            ResultAction.OpenContactChannel(number = choice.number, channel = choice.channel, requiresAccess = menu.requiresAccess)
        }

        is ResultChoice.DialNumber -> {
            val dial = result.action as? ResultAction.Dial ?: return null
            if (choice.number !in dial.numbers) return null
            dial.copy(numbers = listOf(choice.number))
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
    val dimension = conversion.dimension
    if (dimension != null && choice != null && choice.unit !in UnitConverter.choices(dimension)) return null
    if (dimension == null && (choice != null && QuickCurrency.entries.none { it.name == choice.unit })) return null
    val amount = (if (swap) conversion.displayedValue(ConversionSide.TO).amount ?: conversion.from.amount else conversion.from.amount) ?: return null
    val expression = "${ConversionInput.explicitAmount(amount)} $from in $to"
    return if (input.parsed.source != null) "${input.text.substringBefore(':')}: $expression" else expression
}
