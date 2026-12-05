package com.simad.global_search.feature.search.model

import com.simad.global_search.core.math.calculator.Calculator
import com.simad.global_search.core.math.calculator.formatCalculationValue
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.conversion.formatConversionResult
import com.simad.global_search.core.search.SearchSource

internal const val PRIMARY_CALCULATION_RESULT_ID = "calculator:0"

internal fun Calculator.Evaluation.toSearchResult(
    id: String,
    showInterpretation: Boolean,
) = SearchResult(
    id = id,
    title = formatCalculationValue(value),
    subtitle = interpretation.takeIf { showInterpretation }.orEmpty(),
    source = SearchSource.CALCULATOR,
    score = 9000,
    action = ResultAction.Copy(value),
    details = CalculationDetails(fraction = fraction),
)

internal fun UnitConverter.Conversion.toSearchResult(
    id: String,
    expression: String,
): SearchResult {
    val output = "${formatConversionResult(preciseValue)} $unit"
    return SearchResult(
        id = id,
        title = output,
        subtitle = interpretation.ifEmpty { expression },
        source = SearchSource.CONVERTER,
        score = 1000,
        action = ResultAction.Copy(text = output, conversionSide = ConversionSide.TO),
        details = SearchResultDetails.Unit(conversion = this),
    )
}
