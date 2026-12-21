package com.simad.global_search.feature.search.ui.layout

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchResultItem
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.presentation.SearchSection
import com.simad.global_search.feature.search.presentation.SearchSectionAction
import com.simad.global_search.feature.search.presentation.SearchSections
import com.simad.global_search.ui.components.handedGridRow
import java.time.LocalDate

internal class SearchSectionLayout(
    val header: SearchGridItem.Header,
    val footer: SearchGridItem.EndCollapse?,
    val section: SearchSection,
    showColumnSuggestion: Boolean,
    rankStartsAtStart: Boolean,
    placeRows: (List<SearchGridItem>) -> List<SearchGridItem>,
) {
    val usesTiles = section.source == SearchSource.APPS || section.source == SearchSource.WEB
    val visualItems: List<SearchGridItem>
    val keyboardResults: List<SearchResult>

    init {
        val results = section.items
        val events = if (section.source == SearchSource.CALENDAR) {
            calendarRows(results, groupByDate = section.groupCalendarByDate)
        } else {
            null
        }
        keyboardResults = events?.map { it.value } ?: results.map { it.result }
        visualItems = placeRows(
            buildList {
                if (showColumnSuggestion) add(SearchGridItem.ColumnSuggestion)
                footer?.let(::add)
                if (events != null) {
                    addAll(events)
                } else {
                    addResultRows(results, section.columns, rankStartsAtStart)
                }
                section.calculationProblem?.let { add(SearchGridItem.Problem(it)) }
                section.drafts.forEachIndexed { index, draft -> add(SearchGridItem.Draft(draft, index + 1)) }
                add(header)
            },
        )
    }
}

internal fun List<SearchSectionLayout>.gridItems(): List<SearchGridItem> = buildList {
    add(SearchGridItem.Bottom)
    this@gridItems.forEach { addAll(it.visualItems) }
}

internal val SearchGridItem.gridSpan: Int
    get() = when (this) {
        is SearchGridItem.Result -> AppGrid.COLUMNS / columns
        is SearchGridItem.EmptyCells -> gridSpan
        else -> AppGrid.COLUMNS
    }

private fun MutableList<SearchGridItem>.addResultRows(
    results: List<SearchResultItem>,
    columns: Int,
    rankStartsAtStart: Boolean,
) {
    val rowCount = (results.size + columns - 1) / columns
    for ((index, start) in results.indices.step(columns).withIndex()) {
        val end = minOf(start + columns, results.size)
        val rowResults = results.subList(start, end)
        val row = rowCount - 1 - index
        val cellsAbove = minOf(columns, results.size - end)
        val firstColumn = if (rankStartsAtStart) 0 else columns - rowResults.size
        val lastColumn = firstColumn + rowResults.lastIndex
        val emptyAt = if (rankStartsAtStart) lastColumn + 1 else 0
        rowResults.handedGridRow(columns = columns, rankStartsAtStart = rankStartsAtStart).forEachIndexed { column, result ->
            if (result != null) {
                val rankInRow = if (rankStartsAtStart) column else columns - 1 - column
                add(
                    SearchGridItem.Result(
                        item = result,
                        row = row,
                        rowCount = rowCount,
                        columns = columns,
                        column = column,
                        neighbor = if (columns == 2 && rowResults.size == 2) rowResults[1 - rankInRow].card as? SearchRowCard else null,
                        shape = searchElementShape(
                            openAbove = rankInRow >= cellsAbove,
                            openBelow = index == 0,
                            openStart = column == firstColumn,
                            openEnd = column == lastColumn,
                        ),
                    ),
                )
            } else if (column == emptyAt) {
                add(
                    SearchGridItem.EmptyCells(
                        source = rowResults.first().result.source,
                        row = row,
                        gridSpan = (columns - rowResults.size) * (AppGrid.COLUMNS / columns),
                    ),
                )
            }
        }
    }
}

private fun searchElementShape(
    openAbove: Boolean,
    openBelow: Boolean,
    openStart: Boolean,
    openEnd: Boolean,
): SearchElementShape = when {
    openStart && openEnd -> when {
        openAbove && openBelow -> SearchElementShape.Single
        openAbove -> SearchElementShape.TopEdge
        openBelow -> SearchElementShape.BottomEdge
        else -> SearchElementShape.Middle
    }

    openStart -> when {
        openAbove && openBelow -> SearchElementShape.StartEdge
        openAbove -> SearchElementShape.TopStartEdge
        openBelow -> SearchElementShape.BottomStartEdge
        else -> SearchElementShape.Middle
    }

    openEnd -> when {
        openAbove && openBelow -> SearchElementShape.EndEdge
        openAbove -> SearchElementShape.TopEndEdge
        openBelow -> SearchElementShape.BottomEndEdge
        else -> SearchElementShape.Middle
    }

    else -> SearchElementShape.Middle
}

private fun calendarRows(
    results: List<SearchResultItem>,
    groupByDate: Boolean,
): List<SearchGridItem.CalendarEvent> {
    val groups = if (groupByDate) {
        results.groupBy { it.result.calendar?.startDate() }.values
    } else {
        listOf(results)
    }
    var order = 0
    var previousDate: LocalDate? = null
    return groups.flatMap { group ->
        group.mapIndexed { index, event ->
            val date = event.result.calendar?.startDate()
            val dayBoundary = order > 0 && date != previousDate
            previousDate = date
            SearchGridItem.CalendarEvent(
                item = event,
                shape = searchElementShape(
                    openAbove = index == group.lastIndex,
                    openBelow = index == 0,
                    openStart = true,
                    openEnd = true,
                ),
                firstInSection = order == 0,
                separateDay = dayBoundary && groupByDate,
                order = order++,
            )
        }
    }
}

internal fun SearchSections.sectionLayouts(
    rankStartsAtStart: Boolean,
    suggestion: SearchSource? = null,
    placeRows: (SearchSection, List<SearchGridItem>) -> List<SearchGridItem> = { _, items -> items },
): List<SearchSectionLayout> = sections.mapIndexed { index, section ->
    val next = sections.getOrNull(index + 1)
    val source = section.source
    SearchSectionLayout(
        header = SearchGridItem.Header(
            source = source,
            accessAction = (section.action as? SearchSectionAction.Access)?.action,
            issue = section.issue,
            hasMore = section.hasMore,
            expanded = section.expanded,
            sectionGapAbove = next != null && !next.collapseAtEnd,
        ),
        footer = SearchGridItem.EndCollapse(source = source, sectionGapAbove = index > 0).takeIf { section.collapseAtEnd },
        section = section,
        showColumnSuggestion = source == suggestion,
        rankStartsAtStart = rankStartsAtStart,
        placeRows = { placeRows(section, it) },
    )
}
