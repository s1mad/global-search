package com.simad.global_search.feature.search.ui.layout

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.presentation.SearchResultItem
import com.simad.global_search.presentation.ServiceArtwork
import com.simad.global_search.presentation.ServiceIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SearchResultSlotsTest {
    @Test
    fun conflictingCrossRowSwapReusesBothOccupiedSlots() {
        val left = tile("left", row = 0, column = 0)
        val right = tile("right", row = 1, column = 1)
        val before = listOf(left, right)
        val after = listOf(right.copy(row = left.row, column = left.column), left.copy(row = right.row, column = right.column))

        assertEquals(before.map(SearchGridItem::key), after.reuseTileSlots(before, sameDirection = true, changedQuery = true).map(SearchGridItem::key))
        assertEquals(after.map(SearchGridItem::key), after.reuseTileSlots(before, sameDirection = true, changedQuery = false).map(SearchGridItem::key))
    }

    @Test
    fun occupiedCellAlongThePathBlocksAMoveEvenWhenTheDestinationIsEmpty() {
        val moving = tile("moving", row = 0, column = 0)
        val blocking = tile("blocking", row = 0, column = 1)
        val moved = moving.copy(column = 2)
        val after = listOf(blocking, moved).reuseTileSlots(listOf(moving, blocking), sameDirection = true, changedQuery = true)

        assertEquals(blocking.key(), after.first().key())
        assertNotEquals(moving.key(), after.last().key())
    }

    @Test
    fun movingIntoAnEmptyCellKeepsTheTileIdentityWhenThePathIsClear() {
        val moving = tile("moving", row = 0, column = 0).copy(slotKey = "previous occupant")
        val stationary = tile("stationary", row = 1, column = 3)
        val moved = moving.copy(row = 1, column = 1, slotKey = null)
        val after = listOf(moved, stationary).reuseTileSlots(listOf(moving, stationary), sameDirection = true, changedQuery = true)

        assertEquals(listOf(moving.key(), stationary.key()), after.map(SearchGridItem::key))
    }

    private fun tile(
        id: String,
        row: Int,
        column: Int,
    ): SearchGridItem.Result = SearchGridItem.Result(
        item = SearchResultItem(
            result = SearchResult(id, id, "", SearchSource.WEB, 0, ResultAction.None),
            card = SearchResultCard.Web(
                title = id,
                localizedTitles = emptyMap(),
                icon = ServiceIcon(ServiceArtwork(), null),
                browserUrl = null,
            ),
        ),
        row = row,
        rowCount = 2,
        columns = 4,
        column = column,
        shape = SearchElementShape.Middle,
    )
}
