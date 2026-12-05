package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.calculator.formatCalculationValue
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.ConversionValue
import com.simad.global_search.feature.search.model.CurrencyResolution
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails

internal data class SearchConversionCard(
    val from: SearchConversionCell,
    val to: SearchConversionCell,
    val currency: Boolean,
    val units: List<SearchUnitChoice>,
    val status: SearchConversionStatus?,
    val canSwap: Boolean,
) : SearchResultCard

internal data class SearchConversionStatus(
    val title: String,
    val loading: Boolean,
    val detail: String? = null,
    val canOpenRateSource: Boolean = false,
) : SearchResultCard

internal data class SearchConversionCell(
    val amount: String?,
    val unit: String,
    val copy: ResultChoice.CopyConversion?,
    val copySequence: Long?,
)

internal data class SearchUnitChoice(
    val unit: String,
    val symbol: String,
)

internal fun SearchResult.conversionCard(
    suggestedCurrencies: Set<QuickCurrency>,
    copied: CopiedResult?,
): SearchResultCard? {
    if (details == SearchResultDetails.ConversionLimit) return SearchConversionStatus(title, loading = false)
    val standaloneStatus = details as? SearchResultDetails.CurrencyStatus
    if (standaloneStatus != null) {
        return SearchConversionStatus(
            title = title,
            loading = standaloneStatus.resolution == CurrencyResolution.Loading,
            detail = subtitle.takeIf(String::isNotBlank),
            canOpenRateSource = action is ResultAction.OpenUrl,
        )
    }
    val conversion = conversion ?: return null
    val dimension = conversion.dimension
    val units = if (dimension == null) {
        QuickCurrency.entries.filter { it in suggestedCurrencies }.map { SearchUnitChoice(it.name, it.symbol) }
    } else {
        UnitConverter.choices(dimension).map { SearchUnitChoice(it, it) }
    }
    val status = when (currencyConversion?.resolution) {
        CurrencyResolution.Loading -> SearchConversionStatus(title, true)
        is CurrencyResolution.Unavailable -> SearchConversionStatus(title, false)
        is CurrencyResolution.Ready, null -> null
    }
    return SearchConversionCard(
        from = conversion.displayedValue(ConversionSide.FROM).cell(ConversionSide.FROM, copied),
        to = conversion.displayedValue(ConversionSide.TO).cell(ConversionSide.TO, copied),
        currency = dimension == null,
        units = units,
        status = status,
        canSwap = conversion.from.unit != conversion.to.unit,
    )
}

private fun ConversionValue.cell(
    side: ConversionSide,
    copied: CopiedResult?,
): SearchConversionCell = SearchConversionCell(
    amount = amount?.let(::formatCalculationValue),
    unit = unit,
    copy = copyText?.let { ResultChoice.CopyConversion(side) },
    copySequence = copied?.takeIf { it.conversionSide == side && it.text == copyText }?.sequence,
)
