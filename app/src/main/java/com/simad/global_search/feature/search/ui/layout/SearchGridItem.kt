package com.simad.global_search.feature.search.ui.layout

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.feature.search.model.PRIMARY_CALCULATION_RESULT_ID
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchResultItem
import com.simad.global_search.feature.search.presentation.SearchRowCard

internal sealed interface SearchGridItem {
    data object Bottom : SearchGridItem

    data object ColumnSuggestion : SearchGridItem

    data class EmptyCells(
        val source: SearchSource,
        val row: Int,
        val gridSpan: Int,
    ) : SearchGridItem

    data class Result(
        val item: SearchResultItem,
        val row: Int,
        val rowCount: Int,
        val columns: Int,
        val column: Int,
        val shape: SearchElementShape,
        val slotKey: String? = null,
        val neighbor: SearchRowCard? = null,
    ) : SearchGridItem {
        val value get() = item.result
    }

    data class CalendarEvent(
        val item: SearchResultItem,
        val shape: SearchElementShape,
        val order: Int,
        val firstInSection: Boolean,
        val separateDay: Boolean,
        val slotKey: String? = null,
    ) : SearchGridItem {
        val value get() = item.result
    }

    data class Header(
        val source: SearchSource,
        val accessAction: SearchAccessAction? = null,
        val issue: IndexIssue? = null,
        val hasMore: Boolean = false,
        val expanded: Boolean = false,
        val sectionGapAbove: Boolean = false,
    ) : SearchGridItem

    data class EndCollapse(
        val source: SearchSource,
        val sectionGapAbove: Boolean,
    ) : SearchGridItem

    data class Draft(
        val draft: SearchDraft,
        val number: Int = 1,
    ) : SearchGridItem {
        constructor(id: Int) : this(SearchDraft(id))

        val id get() = draft.id
    }

    data class Problem(val value: CalculationProblem) : SearchGridItem

    val result: SearchResult?
        get() = when (this) {
            is Result -> value
            is CalendarEvent -> value
            else -> null
        }
}

internal fun SearchGridItem.key(): String = when (this) {
    SearchGridItem.Bottom -> "results_bottom"
    SearchGridItem.ColumnSuggestion -> "column_suggestion"
    is SearchGridItem.EmptyCells -> "empty_cells_${source}_$row"
    is SearchGridItem.Result -> slotKey ?: value.id
    is SearchGridItem.CalendarEvent -> slotKey ?: "agenda_${value.id}"
    is SearchGridItem.Header -> "header_$source"
    is SearchGridItem.EndCollapse -> "footer_$source"
    is SearchGridItem.Draft -> "calculation_draft_$id"
    is SearchGridItem.Problem -> PRIMARY_CALCULATION_RESULT_ID
}
