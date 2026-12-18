package com.simad.global_search

import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.ui.state.SearchResultFrame
import org.junit.Assert.assertSame
import org.junit.Test

class SearchResultFrameTest {
    private val initial = SearchUiState(input = SearchInput.start("cat"))
    private val next = initial.copy(input = SearchInput.start("cats"), inputRevision = 1)

    @Test
    fun reopeningKeepsThePreviousLayoutOnlyUntilTheKeyboardIsReady() {
        val frame = SearchResultFrame(initial)
        val cleared = next.copy(input = SearchInput())

        assertSame(initial, frame.stateForDisplay(cleared, restoringKeyboard = true))
        assertSame(cleared, frame.stateForDisplay(cleared, restoringKeyboard = false))
        assertSame(next, frame.stateForDisplay(next, restoringKeyboard = true))
        val changed = cleared.copy(device = DeviceData(permissions = DevicePermissions(contacts = true)))
        assertSame(changed, frame.stateForDisplay(changed, restoringKeyboard = true))
    }

    @Test
    fun readyResultsWaitForTheEditedTextToDraw() {
        val frame = SearchResultFrame(initial)
        frame.edited(next.input.text, next.inputRevision)

        frame.editorDrawn(next.inputRevision) { "cat" }
        assertSame(initial, frame.stateForDisplay(next))

        frame.editorDrawn(next.inputRevision) { "cats" }
        assertSame(next, frame.stateForDisplay(next))
    }

    @Test
    fun anotherEditDoesNotHoldResultsForTextThatAlreadyDrew() {
        val frame = SearchResultFrame(initial)
        frame.edited(next.input.text, next.inputRevision)
        frame.editorDrawn(initial.inputRevision) { "cats" }

        val newest = next.copy(input = initial.input, inputRevision = 2)
        frame.edited(newest.input.text, newest.inputRevision)

        assertSame(next, frame.stateForDisplay(next))
        frame.displayed(next)
        assertSame(next, frame.stateForDisplay(newest))
        frame.editorDrawn(newest.inputRevision) { "cat" }
        assertSame(newest, frame.stateForDisplay(newest))
    }

    @Test
    fun readyResultsPublishAcrossSuccessiveEditsWithoutWaitingForAPause() {
        val frame = SearchResultFrame(initial)
        frame.edited(next.input.text, next.inputRevision)
        assertSame(initial, frame.stateForDisplay(next))
        frame.editorDrawn(next.inputRevision) { next.input.text }

        val newest = next.copy(input = SearchInput.start("catsu"), inputRevision = 2)
        frame.edited(newest.input.text, newest.inputRevision)
        assertSame(newest, frame.stateForDisplay(newest))
        frame.displayed(newest)
        frame.editorDrawn(newest.inputRevision) { newest.input.text }

        val after = newest.copy(input = SearchInput.start("catsup"), inputRevision = 3)
        frame.edited(after.input.text, after.inputRevision)
        assertSame(newest, frame.stateForDisplay(after))
    }

    @Test
    fun returningToTheOldTextStillWaitsForItsNewRevisionToDraw() {
        val frame = SearchResultFrame(initial)
        frame.edited(next.input.text, next.inputRevision)
        val newest = next.copy(input = initial.input, inputRevision = 2)
        frame.edited(newest.input.text, newest.inputRevision)

        assertSame(initial, frame.stateForDisplay(newest))
        frame.editorDrawn(newest.inputRevision) { "cat" }
        assertSame(newest, frame.stateForDisplay(newest))
    }

    @Test
    fun loadingCanUpdateTheDisplayedQueryBeforeTheNextOneDraws() {
        val settled = initial.copy(sections = initial.sections.copy(showLoading = false))
        val frame = SearchResultFrame(settled)
        frame.edited(next.input.text, next.inputRevision)

        assertSame(initial, frame.stateForDisplay(initial))
    }

    @Test
    fun permissionChangesAndImmediateEditsBypassTheDrawCheck() {
        val frame = SearchResultFrame(initial)
        frame.edited(next.input.text, next.inputRevision)
        val permissions = next.copy(device = DeviceData(permissions = DevicePermissions(contacts = true)))
        assertSame(permissions, frame.stateForDisplay(permissions))

        frame.edited("", revision = null)
        val cleared = next.copy(input = SearchInput(), inputRevision = 2)
        assertSame(cleared, frame.stateForDisplay(cleared))
    }
}
