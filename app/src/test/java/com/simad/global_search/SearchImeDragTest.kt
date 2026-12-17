package com.simad.global_search

import androidx.compose.ui.unit.Density
import com.simad.global_search.feature.search.ui.input.SearchImeDismissal
import com.simad.global_search.feature.search.ui.input.SearchImeDrag
import com.simad.global_search.feature.search.ui.input.SearchImeDragSession
import com.simad.global_search.feature.search.ui.input.SearchImeInsets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchImeDragTest {
    @Test
    fun dragTracksTheFingerInBothDirectionsAndStopsAtTheKeyboardBounds() = runTest {
        val drag = drag()
        drag.moveTo(80f)
        assertEquals(80f, drag.distance, 0f)
        drag.moveTo(40f)
        assertEquals(40f, drag.distance, 0f)
        drag.moveTo(-10f)
        assertEquals(0f, drag.distance, 0f)
        drag.moveTo(500f)
        assertEquals(300f, drag.distance, 0f)
        drag.cancel()
        assertFalse(drag.released.await())
    }

    @Test
    fun distanceOrAConfirmedFlingDismissesWhileShortDragReturns() = runTest {
        suspend fun hidesAfter(
            distance: Float,
            velocity: Float,
        ): Boolean {
            val drag = drag()
            drag.moveTo(distance)
            drag.release(velocity)
            return drag.released.await()
        }

        assertTrue(hidesAfter(100f, 0f))
        assertFalse(hidesAfter(50f, 0f))
        assertTrue(hidesAfter(50f, 1_000f))
        assertFalse(hidesAfter(50f, -1_000f))
        assertFalse(hidesAfter(10f, 1_000f))
    }

    @Test
    fun aFloatingKeyboardRequiresAConfirmedGestureEvenWithoutInsets() = runTest {
        val reversed = drag(keyboardHeight = null)
        reversed.moveTo(110f)
        reversed.moveTo(35f)
        reversed.release(0f)
        assertFalse(reversed.released.await())

        val confirmed = drag(keyboardHeight = null)
        confirmed.moveTo(110f)
        confirmed.release(0f)
        assertTrue(confirmed.released.await())
    }

    @Test
    fun draggingDuringOpeningUsesTheVisibleHeightAndStopsTheLateShow() = runTest {
        val ime = ImeFixture(this, control = { session ->
            session.awaitSettled { drag -> session.settle(drag, drag.released.await()) }
        })
        val lateShow = CompletableDeferred<Unit>()
        var openingCancelled = false
        launch {
            ime.dismissal.openAutomatically {
                try {
                    lateShow.await()
                    ime.shows++
                } finally {
                    openingCancelled = true
                }
            }
        }
        runCurrent()

        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(60f)
        assertEquals(20f, drag.bottom, 0f)
        drag.moveTo(120f)
        drag.release(0f)
        lateShow.complete(Unit)
        runCurrent()

        assertTrue(openingCancelled)
        assertEquals(0, ime.shows)
        assertEquals(1, ime.hides)
        assertFalse(ime.dismissal.isRunning)
    }

    @Test
    fun cancelledControlStillHidesAfterConfirmationButDoesNotHideAfterAnInterruptedGesture() = runTest {
        val lostControl = CompletableDeferred<Unit>()
        val ime = ImeFixture(this, control = {
            lostControl.await()
            null
        })
        val interrupted = requireNotNull(ime.dismissal.begin())
        interrupted.moveTo(120f)
        interrupted.cancel()
        lostControl.complete(Unit)
        runCurrent()
        assertEquals(0, ime.hides)
        assertEquals(1, ime.shows)

        val confirmed = requireNotNull(ime.dismissal.begin())
        confirmed.moveTo(120f)
        confirmed.release(0f)
        runCurrent()
        assertEquals(1, ime.hides)
        assertFalse(ime.dismissal.isRunning)
    }

    @Test
    fun aNewSwipeStartsFromTheCurrentInsetsAndReplacesThePreviousRelease() = runTest {
        val settle = CompletableDeferred<Unit>()
        val ime = ImeFixture(this, control = { session ->
            session.awaitSettled { drag ->
                val hide = drag.released.await()
                settle.await()
                session.settle(drag, hide)
            }
        })
        val first = requireNotNull(ime.dismissal.begin())
        first.moveTo(120f)
        first.release(0f)
        runCurrent()

        ime.insets = SearchImeInsets(bottom = 45, target = 300, visible = true, expectsSoftKeyboard = true)
        val second = requireNotNull(ime.dismissal.begin())
        second.moveTo(30f)
        assertEquals(15f, second.bottom, 0f)
        second.cancel()
        settle.complete(Unit)
        runCurrent()

        assertEquals(0, ime.hides)
        assertFalse(ime.dismissal.isRunning)
    }

    @Test
    fun reopeningTheFieldCancelsTheDeferredHide() = runTest {
        val ime = ImeFixture(this, control = { awaitCancellation() })
        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(120f)
        drag.release(0f)
        ime.dismissal.cancel()
        runCurrent()

        assertEquals(0, ime.hides)
        assertFalse(ime.dismissal.isRunning)
    }

    @Test
    fun aHardwareKeyboardLeavesTheDragToTheGridUntilTheScreenKeyboardAppears() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = false)
        launch { ime.dismissal.openAutomatically { awaitCancellation() } }
        runCurrent()

        assertNull(ime.dismissal.begin())

        ime.insets = ime.insets.copy(target = 300)
        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(120f)
        drag.release(0f)
        runCurrent()
        assertEquals(1, ime.hides)
    }

    @Test
    fun aPendingScreenKeyboardCanBeDismissedBeforeTheFirstInsets() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = true)
        launch { ime.dismissal.openAutomatically { awaitCancellation() } }
        runCurrent()

        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(120f)
        drag.release(0f)
        runCurrent()
        assertEquals(1, ime.hides)
    }

    @Test
    fun returningFromSettingsCanBeDismissedBeforeTheFirstInsets() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = true)
        assertNull(ime.dismissal.begin())

        ime.dismissal.openAutomatically { ime.shows++ }
        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(120f)
        drag.release(0f)
        runCurrent()

        assertEquals(1, ime.hides)
        assertNull(ime.dismissal.begin())
    }

    @Test
    fun reopeningByTouchCanBeDismissedBeforeTheFirstInsets() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = true)
        assertNull(ime.dismissal.begin())

        ime.dismissal.expectKeyboardOpening()
        val drag = requireNotNull(ime.dismissal.begin())
        drag.moveTo(120f)
        drag.release(0f)
        runCurrent()

        assertEquals(1, ime.hides)
        assertNull(ime.dismissal.begin())
    }

    @Test
    fun touchingTheFieldLeavesScrollingAvailableWhenTheScreenKeyboardIsDisabled() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = false)
        ime.dismissal.expectKeyboardOpening()

        assertNull(ime.dismissal.begin())
    }

    @Test
    fun aTapStopsReservingTheDragIfTheKeyboardNeverAppears() = runTest {
        val ime = ImeFixture(this, control = { null })
        ime.insets = SearchImeInsets(bottom = 0, target = 0, visible = false, expectsSoftKeyboard = true)
        ime.dismissal.expectKeyboardOpening()
        advanceUntilIdle()

        assertNull(ime.dismissal.begin())
    }

    private class ImeFixture(
        scope: TestScope,
        control: suspend (SearchImeDragSession) -> Boolean?,
    ) {
        var insets = SearchImeInsets(bottom = 80, target = 300, visible = true, expectsSoftKeyboard = true)
        var shows = 0
        var hides = 0
        val dismissal = SearchImeDismissal(
            scope = scope,
            density = Density(1f),
            readInsets = { insets },
            control = control,
            showKeyboard = { shows++ },
            hideKeyboard = { hides++ },
        )
    }

    private fun drag(keyboardHeight: Float? = 300f) = SearchImeDrag(keyboardHeight, dismissDistance = 96f, flingDistance = 24f, flingVelocity = 800f)
}
