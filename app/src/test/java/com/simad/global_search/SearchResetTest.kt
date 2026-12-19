package com.simad.global_search

import com.simad.global_search.feature.search.model.SearchReset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResetTest {
    private var clears = 0
    private val edited = SearchReset(pristine = false) { _, _ -> clears++ }

    @Test
    fun onlyVisibleSearchClearsAnEditedQueryInPlace() {
        assertFalse(edited.tryReuse(keyboardHeight = 720, opensSettings = false, query = null))
        assertEquals(0, clears)
        assertTrue(edited.tryReuse(keyboardHeight = 720, opensSettings = false, query = null, visible = true))
        assertEquals(1, clears)
    }

    @Test
    fun hiddenKeyboardAndBackgroundRequestsRequireANewScreen() {
        assertFalse(edited.tryReuse(keyboardHeight = 0, opensSettings = false, query = null))
        assertFalse(edited.tryReuse(keyboardHeight = 720, opensSettings = false, query = "maps"))
        assertFalse(edited.tryReuse(keyboardHeight = 720, opensSettings = true, query = null))
        assertEquals(0, clears)
    }

    @Test
    fun visibleSearchReplacesTheQueryAndRespectsSelection() {
        val edits = mutableListOf<Pair<String, Boolean>>()
        val search = SearchReset(pristine = false) { query, select -> edits.add(query to select) }
        assertTrue(search.tryReuse(720, false, "camera", visible = true, select = true))
        assertTrue(search.tryReuse(720, false, "camera", visible = true))
        assertFalse(search.tryReuse(0, false, "maps", visible = true))
        assertFalse(search.tryReuse(720, true, "maps", visible = true))
        assertEquals(listOf("camera" to true, "camera" to false), edits)
    }

    @Test
    fun repeatedEmptySearchKeepsTheExistingScreenWithoutEditing() {
        val empty = SearchReset(pristine = true) { _, _ -> clears++ }
        assertTrue(empty.tryReuse(keyboardHeight = 720, opensSettings = false, query = ""))
        assertTrue(empty.tryReuse(keyboardHeight = 720, opensSettings = false, query = null))
        assertFalse(empty.tryReuse(keyboardHeight = 0, opensSettings = false, query = null))
        assertEquals(0, clears)
    }
}
