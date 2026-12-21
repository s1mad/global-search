package com.simad.global_search.feature.search.ui.layout

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchResultItem
import com.simad.global_search.feature.search.presentation.SearchRowBadge
import com.simad.global_search.feature.search.presentation.SearchRowCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchItemMeasurementsTest {
    @Test
    fun scaledRowMeasurementFollowsContentAndWidthAcrossCollapse() {
        val measurements = SearchItemMeasurements(adaptiveRows = true)
        val card = SearchRowCard(SearchCardText.Plain("Map"), null, SearchRowBadge.GlobalSearch)
        val result = SearchResult("map", "Map", "", SearchSource.ACTIONS, 0, ResultAction.None)
        val row = SearchGridItem.Result(
            item = SearchResultItem(result, card),
            row = 2,
            rowCount = 3,
            columns = 2,
            column = 0,
            shape = SearchElementShape.Middle,
            neighbor = card.copy(title = SearchCardText.Plain("Open the alarm clock")),
        )
        measurements.retain(listOf(row))
        measurements.record(row, row.key(), 96)
        assertEquals(96, measurements.heightOf(row.copy(row = 0, rowCount = 1)))
        assertNull(measurements.heightOf(row.copy(neighbor = null)))
        assertNull(measurements.heightOf(row.copy(columns = 1)))
        assertNull(measurements.heightOf(row.copy(item = row.item.copy(card = card.copy(subtitle = SearchCardText.Plain("Here"))))))
    }

    @Test
    fun headerRetainsBothExpandedStatesForCollapse() {
        val measurements = SearchItemMeasurements()
        val collapsed = SearchGridItem.Header(SearchSource.CALCULATOR, hasMore = true)
        val expanded = collapsed.copy(hasMore = false, expanded = true, sectionGapAbove = true)
        measurements.retain(listOf(collapsed))
        measurements.record(collapsed, collapsed.key(), 40)
        measurements.retain(listOf(expanded))
        measurements.record(expanded, expanded.key(), 60)

        assertEquals(40, measurements.heightOf(collapsed))
        assertEquals(60, measurements.heightOf(expanded))
        measurements.retain(listOf(collapsed))
        assertEquals(40, measurements.heightOf(collapsed))
        assertEquals(60, measurements.heightOf(expanded))
        assertNull(measurements.heightOf(collapsed.copy(hasMore = false)))
    }

    @Test
    fun editedSlotOnlyReturnsItsLatestMeasurement() {
        val measurements = SearchItemMeasurements()
        val original = SearchGridItem.Draft(SearchDraft(1, "first"))
        val changed = SearchGridItem.Draft(SearchDraft(1, "second"))
        measurements.retain(listOf(original))
        measurements.record(original, original.key(), 40)

        assertNull(measurements.heightOf(changed))
        measurements.retain(listOf(changed))
        measurements.record(changed, changed.key(), 40)
        assertEquals(40, measurements.heightOf(changed))
        assertNull(measurements.heightOf(original))

        measurements.retain(listOf(original))
        measurements.record(original, original.key(), 60)
        assertEquals(60, measurements.heightOf(original))
        assertNull(measurements.heightOf(changed))
    }

    @Test
    fun retainingActiveEntriesDiscardsRemovedAndChangedMeasurements() {
        val measurements = SearchItemMeasurements()
        val original = SearchGridItem.Draft(SearchDraft(1, "first"))
        val changed = SearchGridItem.Draft(SearchDraft(1, "second"))
        val removed = SearchGridItem.Draft(SearchDraft(2, "removed"))
        val unchanged = SearchGridItem.Draft(SearchDraft(3, "unchanged"))
        measurements.retain(listOf(original, removed, unchanged))
        listOf(original, removed, unchanged).forEach { measurements.record(it, it.key(), 40) }

        measurements.retain(listOf(changed, unchanged))
        assertNull(measurements.heightOf(original))
        assertNull(measurements.heightOf(changed))
        assertNull(measurements.heightOf(removed))
        assertEquals(40, measurements.heightOf(unchanged))
        measurements.record(removed, removed.key(), 80)
        measurements.record(original, original.key(), 80)
        assertNull(measurements.heightOf(removed))
        assertNull(measurements.heightOf(changed))

        measurements.retain(listOf(original, removed, unchanged))
        assertNull(measurements.heightOf(original))
        assertNull(measurements.heightOf(removed))
        measurements.record(removed, removed.key(), 50)
        assertEquals(50, measurements.heightOf(removed))
    }
}
