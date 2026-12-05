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
): List<SearchSectionLayout> {
    val history = remember { SearchRowSlotHistory() }
    val direction = LocalLayoutDirection.current
    val layouts = remember(sections.sections, rankStartsAtStart, direction) {
        sections.sectionLayouts(rankStartsAtStart) { section, items ->
            val previous = history.layouts.firstOrNull { it.section.source == section.source }
            if (section.source == SearchSource.APPS || section.source == SearchSource.WEB) {
                items.reuseTileSlots(previous?.visualItems.orEmpty(), history.direction == direction)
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

private fun List<SearchGridItem>.reuseRowSlots(
    section: SearchSection,
    previous: SearchSectionLayout?,
): List<SearchGridItem> {
    if (previous == null) return this
    val oldOrigin = previous.section.origin
    val origin = section.origin
    val changedQuery = oldOrigin != null && origin != null && oldOrigin.sourceFilter == origin.sourceFilter && oldOrigin.query != origin.query
    val oldItems = previous.visualItems
    val oldAliases = oldItems.filter(SearchGridItem::hasRowSlotKey)
    if ((!changedQuery && oldAliases.isEmpty()) || none { it.rowPosition() != null }) return this
    val reused = if (changedQuery) {
        val byPosition = oldItems.mapNotNull { item -> item.rowPosition()?.let { it to item.key() } }.toMap()
        map { byPosition[it.rowPosition()] }
    } else {
        val byResult = oldAliases.associate { it.result?.id to it.key() }
        map { byResult[it.result?.id] }
    }
    val oldKeys = (if (changedQuery) oldItems else oldAliases).mapTo(mutableSetOf(), SearchGridItem::key)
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

private fun SearchGridItem.Result.tilePosition(): SearchTilePosition = SearchTilePosition(rowCount - 1 - row, column)

private fun SearchGridItem.Result.hasTileArtwork(): Boolean = item.card is SearchResultCard.App || item.card is SearchResultCard.Web

internal fun List<SearchGridItem>.reuseTileSlots(
    previous: List<SearchGridItem>,
    sameDirection: Boolean,
): List<SearchGridItem> {
    val old = previous.filterIsInstance<SearchGridItem.Result>().filter { it.hasTileArtwork() }
    if (old.isEmpty()) return this
    val current = filterIsInstance<SearchGridItem.Result>().filter { it.hasTileArtwork() }
    val oldById = old.associateBy { it.value.id }
    val currentIds = current.mapTo(mutableSetOf()) { it.value.id }
    val departedByPosition = if (sameDirection) {
        old.filter { it.value.id !in currentIds }.associateBy { it.tilePosition() }
    } else {
        emptyMap()
    }
    val oldKeys = previous.mapTo(mutableSetOf(), SearchGridItem::key)
    val assigned = mutableSetOf<String>()
    return map { entry ->
        if (entry !is SearchGridItem.Result || !entry.hasTileArtwork()) return@map entry
        val id = entry.value.id
        val retained = oldById[id] ?: departedByPosition[entry.tilePosition()]
        val defaultKey = entry.key()
        val key = retained?.key() ?: if (defaultKey !in oldKeys && defaultKey !in assigned) {
            defaultKey
        } else {
            generateSequence(1) { it + 1 }.map { "search_tile_${id}_$it" }.first { it !in oldKeys && it !in assigned }
        }
        assigned.add(key)
        if (key == defaultKey) entry else entry.copy(slotKey = key)
    }
}
