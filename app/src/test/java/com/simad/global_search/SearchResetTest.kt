package com.simad.global_search

import com.simad.global_search.feature.search.model.SearchReset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResetTest {
    private var clears = 0
    private val edited = SearchReset(pristine = false) { clears++ }

    @Test
    fun onlyLauncherClearsAnEditedQueryInPlace() {
        assertFalse(edited.tryReuse(fromLauncher = false, keyboardHeight = 720, opensSettings = false, query = null))
        assertEquals(0, clears)
        assertTrue(edited.tryReuse(fromLauncher = true, keyboardHeight = 720, opensSettings = false, query = null))
        assertEquals(1, clears)
    }

    @Test
    fun hiddenKeyboardAndExplicitRequestsRequireANewScreen() {
        for (launcher in listOf(false, true)) {
            assertFalse(edited.tryReuse(launcher, keyboardHeight = 0, opensSettings = false, query = null))
            assertFalse(edited.tryReuse(launcher, keyboardHeight = 720, opensSettings = false, query = "maps"))
            assertFalse(edited.tryReuse(launcher, keyboardHeight = 720, opensSettings = true, query = null))
        }
        assertEquals(0, clears)
    }

    @Test
    fun repeatedEmptySearchKeepsTheExistingScreenWithoutEditing() {
        val empty = SearchReset(pristine = true) { clears++ }
        assertTrue(empty.tryReuse(fromLauncher = false, keyboardHeight = 720, opensSettings = false, query = ""))
        assertTrue(empty.tryReuse(fromLauncher = true, keyboardHeight = 720, opensSettings = false, query = null))
        assertFalse(empty.tryReuse(fromLauncher = false, keyboardHeight = 0, opensSettings = false, query = null))
        assertEquals(0, clears)
    }
}
