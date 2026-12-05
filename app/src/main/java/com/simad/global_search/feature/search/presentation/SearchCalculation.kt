package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.search.SourceQuery
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchProviderPhase

internal data class SearchCalculation(
    val numericKeyboard: Boolean = false,
    val drafts: SearchDrafts = SearchDrafts(),
    val available: Boolean = false,
    val recognizedMath: Boolean = false,
    val calculatorMode: Boolean = false,
    val workspaceVisible: Boolean = false,
    val problem: CalculationProblem? = null,
    val awaitingAnswer: Boolean = false,
    private val startsWithDigit: Boolean = false,
    private val enabled: Boolean = false,
    private val source: SearchSource? = null,
) {
    val focusedDraftId: Int? get() = drafts.focusedId
    val showControls: Boolean get() = available && (startsWithDigit || calculatorMode || focusedDraftId != null)

    fun edit(
        text: String,
        insertedLineBreak: Boolean,
    ): SearchTextEdit? {
        val limited = text.take(MAX_SEARCH_QUERY_LENGTH)
        val hasLineBreak = '\n' in limited || '\r' in limited
        val acceptsLineBreaks = (insertedLineBreak || hasLineBreak) && acceptsLineBreaks(limited)
        if (insertedLineBreak && !calculatorMode && !acceptsLineBreaks) return null
        return if (hasLineBreak && acceptsLineBreaks) {
            normalizeCalculation(limited)
        } else {
            SearchTextEdit(limited.replace('\n', ' ').replace('\r', ' '))
        }
    }

    private fun acceptsLineBreaks(text: String): Boolean {
        if (!enabled) return false
        val parsed = SourceQuery.parse(text)
        return when (parsed.source) {
            SearchSource.CALCULATOR -> true
            null -> MathInput.looksLikeCalculation(parsed.query)
            else -> false
        }
    }

    fun prepare(state: SearchUiState): SearchCalculation {
        val calculator = state.sources[SearchSource.CALCULATOR]
        val converter = state.sources[SearchSource.CONVERTER]
        val arithmetic = calculator?.analysis as? SearchAnalysis.Calculator
        val conversion = converter?.analysis as? SearchAnalysis.Converter
        val recognizedMath = arithmetic?.recognized == true
        val hasCalculations = calculator?.current == true && !calculator.visible.isNullOrEmpty()
        val hasConversions = converter?.current == true && !converter.visible.isNullOrEmpty()
        val source = state.sourceFilter
        val recognizedCurrency = conversion?.explicitCurrency == true
        val recognizedUnit = conversion?.unit == true
        val enabled = SearchSource.CALCULATOR in state.preferences.enabled
        val available = enabled && (source == null || source == SearchSource.CALCULATOR)
        val query = state.input.parsed.query
            .trimStart()
        val startsWithDigit = query.firstOrNull()?.isDigit() == true
        val looksLikeMath = available && MathInput.looksLikeCalculation(query)
        val mode = available && !recognizedCurrency && (
            source == SearchSource.CALCULATOR || ((recognizedMath || looksLikeMath) && !recognizedUnit) || hasCalculations
        )
        val visible = available && ((mode && (!recognizedUnit || hasCalculations)) || focusedDraftId != null)
        val awaitingAnswer = mode && this.source == source && (looksLikeMath || source == SearchSource.CALCULATOR) && (
            calculator?.phase == SearchProviderPhase.Pending ||
                (arithmetic?.problem != null && converter?.phase == SearchProviderPhase.Pending)
        )
        val problem = when {
            !mode || focusedDraftId != null || hasCalculations || hasConversions -> null
            awaitingAnswer -> this.problem
            converter?.phase != SearchProviderPhase.Pending -> arithmetic?.problem
            else -> null
        }
        return copy(
            available = available,
            recognizedMath = recognizedMath,
            calculatorMode = mode,
            workspaceVisible = visible,
            problem = problem,
            awaitingAnswer = awaitingAnswer,
            startsWithDigit = startsWithDigit,
            enabled = enabled,
            source = source,
        )
    }
}
