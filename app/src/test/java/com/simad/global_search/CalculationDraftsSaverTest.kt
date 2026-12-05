package com.simad.global_search

import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchDrafts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculationDraftsSaverTest {
    @Test
    fun restoresLegacyTextWithoutPreviousAnswers() {
        val legacy = arrayListOf<Any>(7, "2+3", 1, 2, "1/3", "5", 9, "1/8", 3, 3, "2", "0.125")
        assertEquals(listOf(SearchDraft(7, "2+3"), SearchDraft(9, "1/8")), SearchDrafts.restore(legacy).drafts)
    }

    @Test
    fun restoresDraftsFromTheCurrentFormat() {
        val drafts = SearchDrafts(drafts = listOf(SearchDraft(2, "x=1"), SearchDraft(4, "x+y=2")), focusedId = 4)
        assertEquals(drafts, SearchDrafts.restore(drafts.save()))
    }

    @Test
    fun restoringMoreThanEightFieldsPreservesThemAndBlocksNewFieldsUntilThereIsRoom() {
        val restored = List(9) { index -> SearchDraft(index + 3) }
        val workspace = SearchDrafts(drafts = restored)
        assertEquals(restored, workspace.drafts)
        assertNull(workspace.add())
        val removed = workspace.remove(restored.first().id)
        assertNull(removed.add())
        val added = requireNotNull(removed.remove(restored[1].id).add())
        assertEquals(12, added.focusedId)
        assertEquals(8, added.drafts.size)
    }
}
