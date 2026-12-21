package com.simad.global_search.feature.search.ui.layout

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.unit.Density
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.ui.theme.AppDimensions

internal data class SearchCollapseTarget(
    val key: Any,
    val offset: Int,
)

internal class SearchCollapseViewport(
    val height: Int,
    val density: Density,
    private val tileHeight: Int,
    private val measurements: SearchItemMeasurements,
) {
    private val spacing = with(density) { ResultRowSpacing.roundToPx() }
    private val gap = with(density) { AppDimensions.SearchResultGap.roundToPx() }

    val anchorScrollOffset: Int get() = -spacing

    fun fits(entries: List<SearchGridItem>): Boolean {
        var total = gap - spacing
        var rowHeight = 0
        var columns = 0
        for (item in entries) {
            val geometry = item.geometry()
            val span = geometry.span
            if (columns + span > AppGrid.COLUMNS) {
                total += rowHeight + spacing
                columns = 0
                rowHeight = 0
            }
            rowHeight = maxOf(rowHeight, heightOf(item, geometry) ?: return false)
            columns += span
            if (columns == AppGrid.COLUMNS) {
                total += rowHeight + spacing
                columns = 0
                rowHeight = 0
            }
            if (total > height) return false
        }
        return total + rowHeight <= height
    }

    private fun heightOf(
        item: SearchGridItem,
        geometry: SearchItemGeometry,
    ): Int? = with(density) {
        val content = when (val rule = geometry.height) {
            is SearchItemHeight.Fixed -> rule.value.roundToPx()
            SearchItemHeight.Row -> if (resultRowHeight() == SearchElementHeight) SearchElementHeight.roundToPx() else measurements.heightOf(item) ?: return null
            SearchItemHeight.Tile -> tileHeight
            SearchItemHeight.Measured -> measurements.heightOf(item) ?: return null
        }
        content + geometry.top.roundToPx() + geometry.bottom.roundToPx()
    }

    fun keyOf(item: SearchGridItem): Any = item.key()
}

internal fun LazyGridState.captureCollapseTarget(
    sections: List<SearchSectionLayout>,
    entries: List<SearchGridItem>,
    viewport: SearchCollapseViewport,
    source: SearchSource,
): (List<SearchGridItem>) -> SearchCollapseTarget? {
    val sectionIndex = sections.indexOfFirst { it.header.source == source }
    val previousItems = if (sectionIndex > 0) sections[sectionIndex - 1].visualItems else emptyList()
    val previousKeys = previousItems.filterNot { it is SearchGridItem.EmptyCells }.mapTo(mutableSetOf(), viewport::keyOf)
    val layout = layoutInfo
    val anchor = layout.visibleItemsInfo
        .firstOrNull {
            it.key in previousKeys &&
                it.offset.y < layout.viewportEndOffset && it.offset.y + it.size.height > layout.viewportStartOffset
        }?.let { SearchCollapseTarget(it.key, -it.offset.y) }
    val firstVisible = firstVisibleItemIndex
    val wasAtField = firstVisible == 0 && firstVisibleItemScrollOffset == 0
    return { collapsed ->
        when {
            viewport.fits(collapsed) -> {
                SearchCollapseTarget(viewport.keyOf(collapsed.first()), 0).takeUnless { wasAtField }
            }

            anchor != null -> {
                anchor
            }

            else -> {
                collapsed.firstOrNull { it.result?.source == source }?.let(viewport::keyOf)?.let { firstKey ->
                    val oldIndex = entries.indexOfFirst { viewport.keyOf(it) == firstKey }
                    SearchCollapseTarget(firstKey, viewport.anchorScrollOffset).takeIf { oldIndex in 0 until firstVisible }
                }
            }
        }
    }
}
