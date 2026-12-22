package com.simad.global_search.feature.search.ui.layout

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.ui.theme.AppDimensions

internal val SearchElementHeight = AppDimensions.BadgeSize + AppDimensions.CardInset * 2

internal fun Density.resultRowHeight(): Dp = maxOf(SearchElementHeight, AppDimensions.ResultTitleLineHeight * fontScale * 2 + AppDimensions.CardInset)

internal val ResultRowSpacing = AppDimensions.ItemGap
internal val ExtraResultSectionGap = AppDimensions.SearchHeaderGap - AppDimensions.SearchResultGap
internal val ResultHeaderHeight = AppDimensions.SectionHeaderHeight

internal sealed interface SearchItemHeight {
    data class Fixed(val value: Dp) : SearchItemHeight

    data object Row : SearchItemHeight

    data object Tile : SearchItemHeight

    data object Measured : SearchItemHeight
}

internal data class SearchItemGeometry(
    val span: Int,
    val height: SearchItemHeight,
    val top: Dp,
    val bottom: Dp,
)

internal fun SearchGridItem.geometry(): SearchItemGeometry {
    val height = when (this) {
        SearchGridItem.Bottom, is SearchGridItem.EmptyCells -> SearchItemHeight.Fixed(0.dp)

        is SearchGridItem.EndCollapse -> SearchItemHeight.Fixed(ResultHeaderHeight)

        is SearchGridItem.CalendarEvent -> SearchItemHeight.Fixed(SearchElementHeight)

        is SearchGridItem.Result -> when (value.source) {
            SearchSource.APPS, SearchSource.WEB -> {
                SearchItemHeight.Tile
            }

            SearchSource.FILES, SearchSource.CONTACTS, SearchSource.SETTINGS, SearchSource.ACTIONS, SearchSource.SMS -> {
                SearchItemHeight.Row
            }

            else -> {
                SearchItemHeight.Measured
            }
        }

        else -> SearchItemHeight.Measured
    }
    val top = when (this) {
        SearchGridItem.ColumnSuggestion -> ExtraResultSectionGap
        is SearchGridItem.Header -> ExtraResultSectionGap.takeIf { sectionGapAbove }
        is SearchGridItem.EndCollapse -> ExtraResultSectionGap.takeIf { sectionGapAbove }
        else -> null
    } ?: 0.dp
    val gap = when (this) {
        SearchGridItem.Bottom, is SearchGridItem.EmptyCells -> ResultRowSpacing

        is SearchGridItem.Header -> if (accessAction == null && issue == null) AppDimensions.SearchHeaderGap else AppDimensions.SearchResultGap

        is SearchGridItem.CalendarEvent -> if (firstInSection || separateDay) AppDimensions.SearchResultGap else ResultRowSpacing

        is SearchGridItem.Result -> if (height != SearchItemHeight.Tile && row < rowCount - 1 && value.source != SearchSource.CONVERTER) {
            ResultRowSpacing
        } else {
            AppDimensions.SearchResultGap
        }

        else -> AppDimensions.SearchResultGap
    }
    return SearchItemGeometry(
        span = gridSpan,
        height = height,
        top = top,
        bottom = gap - ResultRowSpacing,
    )
}

internal class SearchItemMeasurements(private val adaptiveRows: Boolean = false) {
    private fun SearchItemHeight.needsMeasurement() = this == SearchItemHeight.Measured || (adaptiveRows && this == SearchItemHeight.Row)

    private val heights = mutableMapOf<MeasurementKey, Int?>()
    private var retainedEntries: List<SearchGridItem>? = null

    fun Modifier.measureSearchItem(
        entry: SearchGridItem,
        key: Any,
        geometry: SearchItemGeometry,
    ): Modifier {
        val padding = padding(top = geometry.top, bottom = geometry.bottom)
        if (!geometry.height.needsMeasurement()) return padding
        return padding.onSizeChanged { size -> record(entry, key, size.height) }
    }

    fun heightOf(entry: SearchGridItem): Int? = heights[entry.measurementKey(entry.key())]

    fun retain(entries: List<SearchGridItem>) {
        if (retainedEntries === entries) return
        retainedEntries = entries
        val measured = entries.filter { it.geometry().height.needsMeasurement() }
        val active = measured.mapTo(mutableSetOf()) { it.measurementKey(it.key()) }
        val headerSlots = measured.filterIsInstance<SearchGridItem.Header>().mapTo(mutableSetOf()) { it.key() }
        heights.keys.retainAll { key ->
            key in active || (key.slot in headerSlots && key.content is SearchGridItem.Header && heights[key] != null)
        }
        active.forEach { key ->
            if (key !in heights) heights[key] = null
        }
    }

    internal fun record(
        entry: SearchGridItem,
        key: Any,
        height: Int,
    ) {
        val measurementKey = entry.measurementKey(key)
        if (measurementKey in heights) heights[measurementKey] = height
    }

    private fun SearchGridItem.measurementKey(slot: Any): MeasurementKey = MeasurementKey(
        slot = slot,
        content = when (this) {
            is SearchGridItem.Header -> copy(sectionGapAbove = false)
            is SearchGridItem.Result -> if (adaptiveRows && item.card is SearchRowCard) RowKey(item.card, neighbor, columns) else value
            is SearchGridItem.Draft -> draft
            is SearchGridItem.Problem -> value
            else -> Unit
        },
    )

    private data class RowKey(
        val card: SearchRowCard,
        val neighbor: SearchRowCard?,
        val columns: Int,
    )

    private data class MeasurementKey(
        val slot: Any,
        val content: Any,
    )
}
