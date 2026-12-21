package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.ui.state.retainedSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetainedSelectionTest {
    private fun results(vararg ids: String) = ids.map { id ->
        SearchResult(id, id, "", SearchSource.FILES, 1, ResultAction.Copy(id))
    }

    @Test
    fun newResultsAndReorderingDoNotChangeAnExplicitSelection() {
        val reordered = results("new", "c", "b", "a")
        assertEquals("b", retainedSelection("b", results("a", "b", "c"), reordered))
        assertEquals("c", retainedSelection("b", reordered, results("a", "c", "new")))
    }

    @Test
    fun simultaneousRemovalsPreferTheNearestSurvivingPredecessor() {
        val previous = results("a", "b", "c", "d", "e")
        assertEquals("b", retainedSelection("d", previous, results("new", "e", "a", "b")))
        assertEquals("a", retainedSelection("d", previous, results("e", "a")))
    }

    @Test
    fun aMissingFirstResultFallsForwardInTheOldOrder() {
        val previous = results("a", "b", "c", "d")
        assertEquals("c", retainedSelection("a", previous, results("new", "d", "c")))
        assertEquals("d", retainedSelection("c", previous, results("new", "d")))
    }

    @Test
    fun anEmptyOrCompletelyReplacedListClearsTheManualChoice() {
        assertNull(retainedSelection("b", results("a", "b"), emptyList()))
        assertNull(retainedSelection("b", results("a", "b"), results("c", "d")))
    }

    @Test
    fun aRestoredSelectionSurvivesWhileWaitingForTheInitialResults() {
        assertEquals("b", retainedSelection("b", emptyList(), emptyList()))
        assertEquals("b", retainedSelection("b", emptyList(), results("a", "b")))
        assertNull(retainedSelection("b", emptyList(), results("a")))
    }
}
