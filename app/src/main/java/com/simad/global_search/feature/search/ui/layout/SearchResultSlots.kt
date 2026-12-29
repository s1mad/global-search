package com.simad.global_search.feature.search.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.presentation.SearchConversionCard
import com.simad.global_search.feature.search.presentation.SearchConversionStatus
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.presentation.SearchSection
import com.simad.global_search.feature.search.presentation.SearchSections

@Composable
internal fun rememberSearchSectionLayouts(
    sections: SearchSections,
    rankStartsAtStart: Boolean,
    suggestion: SearchSource? = null,
): List<SearchSectionLayout> {
    val history = remember { SearchRowSlotHistory() }
    val direction = LocalLayoutDirection.current
    val layouts = remember(sections.sections, rankStartsAtStart, direction, suggestion) {
        sections.sectionLayouts(rankStartsAtStart, suggestion) { section, items ->
            val previous = history.layouts.firstOrNull { it.section.source == section.source }
            if (section.source == SearchSource.APPS || section.source == SearchSource.WEB) {
                items.reuseTileSlots(
                    previous = previous?.visualItems.orEmpty(),
                    sameDirection = history.direction == direction,
                    changedQuery = section.changesQueryFrom(previous?.section),
                )
            } else {
                items.reuseRowSlots(section, previous)
            }
        }
    }
    SideEffect {
        history.layouts = layouts
        history.direction = direction
    }
    return layouts
}

private class SearchRowSlotHistory {
    var layouts = emptyList<SearchSectionLayout>()
    var direction: LayoutDirection? = null
}

private data class SearchRowPosition(
    val row: Int,
    val column: Int,
    val columns: Int,
    val kind: SearchRowKind,
)

private enum class SearchRowKind { Row, Calendar, Conversion }

private fun SearchGridItem.rowPosition(): SearchRowPosition? = when (this) {
    is SearchGridItem.Result -> when (item.card) {
        is SearchRowCard -> SearchRowPosition(rowCount - 1 - row, column, columns, SearchRowKind.Row)
        is SearchConversionCard, is SearchConversionStatus -> SearchRowPosition(rowCount - 1 - row, column, columns, SearchRowKind.Conversion)
        else -> null
    }

    is SearchGridItem.CalendarEvent -> when (item.card) {
        is SearchResultCard.Calendar -> SearchRowPosition(order, 0, 1, SearchRowKind.Calendar)
        is SearchRowCard -> SearchRowPosition(order, 0, 1, SearchRowKind.Row)
        else -> null
    }

    else -> null
}

private fun SearchSection.changesQueryFrom(previous: SearchSection?): Boolean {
    val oldOrigin = previous?.origin ?: return false
    val newOrigin = origin ?: return false
    return oldOrigin.sourceFilter == newOrigin.sourceFilter && oldOrigin.query != newOrigin.query
}

private fun List<SearchGridItem>.reuseRowSlots(
    section: SearchSection,
    previous: SearchSectionLayout?,
): List<SearchGridItem> {
    if (previous == null) return this
    val changedQuery = section.changesQueryFrom(previous.section)
    val oldAliases = previous.visualItems.filter(SearchGridItem::hasRowSlotKey)
    if ((!changedQuery && oldAliases.isEmpty()) || none { it.rowPosition() != null }) return this
    val reused = if (changedQuery) {
        val byPosition = previous.visualItems.mapNotNull { item -> item.rowPosition()?.let { it to item.key() } }.toMap()
        map { byPosition[it.rowPosition()] }
    } else {
        val byResult = oldAliases.associate { it.result?.id to it.key() }
        map { byResult[it.result?.id] }
    }
    val oldKeys = (if (changedQuery) previous.visualItems else oldAliases).mapTo(mutableSetOf(), SearchGridItem::key)
    val assigned = reused.filterNotNull().toMutableSet()
    return mapIndexed { index, item ->
        if (item.rowPosition() == null) return@mapIndexed item
        val defaultKey = item.key()
        val key = reused[index] ?: if (defaultKey !in assigned && defaultKey !in oldKeys) {
            defaultKey
        } else {
            generateSequence(1) { it + 1 }
                .map { "search_row_${section.source}_${item.result?.id}_$it" }
                .first { it !in assigned && it !in oldKeys }
        }
        assigned.add(key)
        if (key == defaultKey) return@mapIndexed item
        when (item) {
            is SearchGridItem.Result -> item.copy(slotKey = key)
            is SearchGridItem.CalendarEvent -> item.copy(slotKey = key)
            else -> item
        }
    }
}

private fun SearchGridItem.hasRowSlotKey(): Boolean = when (this) {
    is SearchGridItem.Result -> slotKey != null
    is SearchGridItem.CalendarEvent -> slotKey != null
    else -> false
}

private data class SearchTilePosition(
    val rowFromField: Int,
    val column: Int,
)

private data class SearchTilePath(
    val start: SearchTilePosition,
    val end: SearchTilePosition,
) {
    private val rows = minOf(start.rowFromField, end.rowFromField)..maxOf(start.rowFromField, end.rowFromField)
    private val columns = minOf(start.column, end.column)..maxOf(start.column, end.column)

    fun covers(position: SearchTilePosition): Boolean = position.rowFromField in rows && position.column in columns

    fun intersects(other: SearchTilePath): Boolean = rows.first <= other.rows.last && rows.last >= other.rows.first &&
        columns.first <= other.columns.last && columns.last >= other.columns.first
}

private fun SearchGridItem.Result.tilePosition(): SearchTilePosition = SearchTilePosition(rowCount - 1 - row, column)

private fun SearchGridItem.Result.hasTileArtwork(): Boolean = item.card is SearchResultCard.App || item.card is SearchResultCard.Web

internal fun List<SearchGridItem>.reuseTileSlots(
    previous: List<SearchGridItem>,
    sameDirection: Boolean,
    changedQuery: Boolean,
): List<SearchGridItem> {
    val old = previous.filterIsInstance<SearchGridItem.Result>().filter(SearchGridItem.Result::hasTileArtwork)
    if (old.isEmpty()) return this
    val current = filterIsInstance<SearchGridItem.Result>().filter(SearchGridItem.Result::hasTileArtwork)
    val oldById = old.associateBy { it.item.result.id }
    val conflicting = if (changedQuery && sameDirection) conflictingTileMoves(oldById, current) else emptySet()
    val retainedIds = current.mapNotNullTo(mutableSetOf()) {
        it.item.result.id
            .takeUnless(conflicting::contains)
    }
    val replacedByPosition = if (sameDirection) {
        old.filter { it.item.result.id !in retainedIds }.associateBy(SearchGridItem.Result::tilePosition)
    } else {
        emptyMap()
    }
    val oldKeys = previous.mapTo(mutableSetOf(), SearchGridItem::key)
    val assigned = mutableSetOf<String>()
    return map { entry ->
        if (entry !is SearchGridItem.Result || !entry.hasTileArtwork()) return@map entry
        val retained = oldById[entry.item.result.id]?.takeIf { entry.item.result.id in retainedIds } ?: replacedByPosition[entry.tilePosition()]
        val defaultKey = entry.key()
        val key = retained?.key() ?: if (defaultKey !in oldKeys && defaultKey !in assigned) {
            defaultKey
        } else {
            generateSequence(1) { it + 1 }.map { "search_tile_${entry.item.result.id}_$it" }.first { it !in oldKeys && it !in assigned }
        }
        assigned.add(key)
        if (key == defaultKey) entry else entry.copy(slotKey = key)
    }
}

private fun conflictingTileMoves(
    oldById: Map<String, SearchGridItem.Result>,
    current: List<SearchGridItem.Result>,
): Set<String> {
    val occupied = oldById.values.map(SearchGridItem.Result::tilePosition)
    val moves = current.mapNotNull { entry ->
        val start = oldById[entry.item.result.id]?.tilePosition() ?: return@mapNotNull null
        val end = entry.tilePosition()
        if (start == end) null else entry.item.result.id to SearchTilePath(start, end)
    }
    return moves.mapNotNullTo(mutableSetOf()) { (id, path) ->
        val occupiedPath = occupied.any { it != path.start && path.covers(it) }
        val crossingPath = moves.any { (otherId, otherPath) -> id != otherId && path.intersects(otherPath) }
        id.takeIf { occupiedPath || crossingPath }
    }
}
