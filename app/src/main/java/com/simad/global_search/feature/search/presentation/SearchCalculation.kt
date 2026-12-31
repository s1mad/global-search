package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.search.SourceQuery
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchProviderPhase

internal enum class SearchKeyboardAction {
    SubmitResult,
    InsertLineBreak,
}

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
    val showControls: Boolean get() = available && (startsWithDigit || calculatorMode || drafts.focusedId != null)

    val keyboardAction: SearchKeyboardAction
        get() = if (calculatorMode) SearchKeyboardAction.InsertLineBreak else SearchKeyboardAction.SubmitResult

    fun edit(text: String): SearchTextEdit {
        val limited = text.take(MAX_SEARCH_QUERY_LENGTH)
        return if (('\n' in limited || '\r' in limited) && acceptsLineBreaks(limited)) {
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
        val recognizedCurrency = conversion?.explicitCurrency == true
        val recognizedUnit = conversion?.unit == true
        val enabled = SearchSource.CALCULATOR in state.preferences.enabled
        val available = enabled && (state.results.sourceFilter == null || state.results.sourceFilter == SearchSource.CALCULATOR)
        val query = state.input.parsed.query
            .trimStart()
        val startsWithDigit = query.firstOrNull()?.isDigit() == true
        val looksLikeMath = available && MathInput.looksLikeCalculation(query)
        val mode = available && !recognizedCurrency && (
            state.results.sourceFilter == SearchSource.CALCULATOR || ((recognizedMath || looksLikeMath) && !recognizedUnit) || hasCalculations
        )
        val visible = available && ((mode && (!recognizedUnit || hasCalculations)) || drafts.focusedId != null)
        val awaitingAnswer = mode && this.source == state.results.sourceFilter && (looksLikeMath || state.results.sourceFilter == SearchSource.CALCULATOR) && (
            calculator?.phase == SearchProviderPhase.Pending ||
                (arithmetic?.problem != null && converter?.phase == SearchProviderPhase.Pending)
        )
        val problem = when {
            !mode || drafts.focusedId != null || hasCalculations || hasConversions -> null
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
            source = state.results.sourceFilter,
        )
    }
}
