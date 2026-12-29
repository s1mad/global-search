package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.calculator.formatCalculationValue
import com.simad.global_search.core.math.calculator.scientificCalculationValue
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult

internal data class CalculationAnswerDisplay(
    val title: String,
    val fraction: String?,
    val scientific: String?,
    val subtitle: String?,
    val monospaced: Boolean,
    val copied: Boolean?,
)

internal fun SearchResult.answerDisplay(copyFeedback: CopiedResult?): CalculationAnswerDisplay {
    val copy = action as? ResultAction.Copy
    return CalculationAnswerDisplay(
        title = title.replace("; ", "\n"),
        fraction = calculation?.fraction?.let { formatCalculationValue(it).replace("; ", "\n") },
        scientific = if (calculation == null) null else copy?.text?.let(::scientificCalculationValue),
        subtitle = subtitle.takeIf { it.isNotBlank() && it != calculation?.fraction },
        monospaced = calculation != null,
        copied = copy?.let { copyFeedback?.matches(id = id, text = it.text) == true },
    )
}
