package com.simad.global_search

import com.simad.global_search.data.calendar.observeCalendar
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarObservationTest {
    @Test
    fun onlyActiveSubscribersRefreshDataAndMinuteTicksDoNotRescanCalendars() = runTest {
        val active = MutableStateFlow(false)
        val selection = MutableStateFlow(0)
        var reads = 0
        var ticks = 0
        var stops = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            observeCalendar(
                active,
                selection,
                refresh = { reads++ },
                tick = { ticks++ },
                stop = { stops++ },
            )
        }
        runCurrent()
        advanceTimeBy(180_000)
        runCurrent()
        assertEquals(
            0,
            reads,
        )
        assertEquals(
            0,
            ticks,
        )
        active.value = true
        runCurrent()
        assertEquals(
            1,
            reads,
        )
        assertEquals(
            1,
            ticks,
        )
        advanceTimeBy(180_000)
        runCurrent()
        assertEquals(
            1,
            reads,
        )
        assertEquals(
            4,
            ticks,
        )
        selection.value = 1
        runCurrent()
        assertEquals(
            2,
            reads,
        )
        active.value = false
        runCurrent()
        val pausedTicks = ticks
        selection.value = 2
        advanceTimeBy(180_000)
        runCurrent()
        assertEquals(
            2,
            reads,
        )
        assertEquals(
            pausedTicks,
            ticks,
        )
        active.value = true
        runCurrent()
        assertEquals(
            3,
            reads,
        )
        assertEquals(
            2,
            stops,
        )
    }
}
