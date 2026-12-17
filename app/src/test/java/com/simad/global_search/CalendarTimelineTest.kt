package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.presentation.CalendarEventStatus
import com.simad.global_search.feature.search.presentation.CalendarTimeline
import com.simad.global_search.feature.search.presentation.EventAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class CalendarTimelineTest {
    private val now = Instant.parse("2026-11-27T12:00:00Z").toEpochMilli()

    @Test
    fun theTodayOverrideFillsRemainingSlotsAndKeepsAllSameDayEvents() {
        val today = event("today", 25)
        val laterToday = event("later", 50)
        val tomorrow = event("tomorrow", 1440)
        val display = CalendarDisplay(allToday = true)
        assertEquals(listOf(today, tomorrow), timeline(listOf(tomorrow, today), display).preview(2))
        assertEquals(listOf(today, laterToday), timeline(listOf(tomorrow, laterToday, today), display).preview(1))
        assertEquals(listOf(today), timeline(listOf(tomorrow, laterToday, today), display.copy(allToday = false)).preview(1))
    }

    @Test
    fun keepsEveryRecentFinishIncludingTheExactBoundaryAndAnEventFromYesterday() {
        val outside = event("outside", -181, end = -121)
        val overnight = event("overnight", -1_000, end = -120)
        val recent = event("recent", -60, end = -1)
        val justEnded = event("just ended", -30, end = 0)
        val next = event("next", 15)
        val display = CalendarDisplay(allToday = false, pastMinutes = 120)
        val events = listOf(recent, overnight, next, outside, recent, justEnded)

        assertEquals(listOf(overnight, recent, justEnded), timeline(events, display).preview(1))
        assertEquals(listOf(next), timeline(events, display.copy(pastMinutes = 0)).preview(1))
    }

    @Test
    fun keepsOngoingAndAllDayEventsAndFillsOnlyTheRemainingPreviewSlots() {
        val ongoing = event("ongoing", -30, end = 15)
        val allDay = event("all day", -720, end = 720, allDay = true)
        val tomorrow = event("tomorrow", 1440)
        val dayAfter = event("day after", 2880)
        val events = listOf(dayAfter, allDay, allDay, tomorrow, ongoing)

        assertEquals(listOf(allDay, ongoing, tomorrow), timeline(events).preview(3))
        assertEquals(listOf(allDay, ongoing), timeline(events, CalendarDisplay(allToday = false)).preview(1))
    }

    @Test
    fun timedEventsShowElapsedTimeOnlyInsideTheConfiguredWindow() {
        val past = event("past", -120, end = -60)
        val atLimit = event("at limit", -180, end = -120)
        val archived = event("archived", -1500, end = -1440)
        val recent = event("recent", -62, end = -2)
        val justEnded = event("just ended", -60, end = 0)
        val inProgress = event("in progress", -59)
        val events = listOf(past, atLimit, archived, recent, justEnded, inProgress)
        val indicators = timeline(events, CalendarDisplay(pastMinutes = 120)).indicators(events)

        assertEquals(CalendarEventStatus.Finished(Duration.ofHours(1)), indicators.getValue(past.id).status)
        assertEquals(CalendarEventStatus.Finished(Duration.ofHours(2)), indicators.getValue(atLimit.id).status)
        assertNull(indicators[archived.id])
        assertEquals(CalendarEventStatus.Finished(Duration.ofMinutes(2)), indicators.getValue(recent.id).status)
        assertEquals(CalendarEventStatus.Finished(Duration.ZERO), indicators.getValue(justEnded.id).status)
        assertNull(indicators.getValue(inProgress.id).status)
        assertEquals(EventAccent.FINISHED, indicators.getValue(justEnded.id).accent)
        assertNull(indicators.getValue(justEnded.id).progress)
    }

    @Test
    fun aDatedSearchUsesTheSameElapsedTimePreference() {
        val past = event("past", -150, end = -90)
        val future = event("future", 1)
        val events = listOf(past, future)
        val disabled = CalendarTimeline(events, now, showAgenda = false, display = CalendarDisplay(pastMinutes = 0), zone = ZoneOffset.UTC)
        val enabled = CalendarTimeline(events, now, showAgenda = false, display = CalendarDisplay(pastMinutes = 120), zone = ZoneOffset.UTC)
        assertEquals(events, disabled.ordered)
        assertTrue(disabled.indicators(events).isEmpty())
        assertEquals(CalendarEventStatus.Finished(Duration.ofMinutes(90)), enabled.indicators(events).getValue(past.id).status)
        assertNull(enabled.indicators(events)[future.id])
    }

    @Test
    fun countdownUsesItsOwnWindowAndIncludesTheExactLimit() {
        val first = event("next", 180)
        val later = event("later", 181)
        val events = listOf(first, later)
        val short = timeline(events, CalendarDisplay(countdownHours = 1, soonMinutes = 0)).indicators(events)
        val long = timeline(events, CalendarDisplay(countdownHours = 3, soonMinutes = 0)).indicators(events)
        assertTrue(short.isEmpty())
        assertEquals(CalendarEventStatus.Countdown(Duration.ofHours(3)), long.getValue(first.id).status)
        assertEquals(EventAccent.DEFAULT, long.getValue(first.id).accent)
        assertNull(long[later.id])
    }

    @Test
    fun upcomingHighlightUsesTheSelectedMinutesWithCountdownDisabled() {
        val atLimit = event("at limit", 120)
        val outside = event("outside", 121)
        val events = listOf(atLimit, outside)
        val display = CalendarDisplay(countdown = false, soonMinutes = 120)
        val highlights = timeline(events, display).indicators(events)
        assertTrue(timeline(events, display.copy(soonMinutes = 30)).indicators(events).isEmpty())
        assertEquals(EventAccent.UPCOMING, highlights.getValue(atLimit.id).accent)
        assertNull(highlights.getValue(atLimit.id).status)
        assertNull(highlights[outside.id])
    }

    @Test
    fun onlyTheNextTimedEventShowsACountdownAndAllDayEventsHaveNoProgress() {
        val active = event("active", -30)
        val next = event("next", 15)
        val later = event("later", 30)
        val allDay = event("allDay", -720, end = 720, allDay = true)
        val results = listOf(active, next, later, allDay)
        val timeline = timeline(results)
        val indicators = timeline.indicators(timeline.ordered)

        assertEquals(EventAccent.ONGOING, indicators.getValue(active.id).accent)
        assertEquals(0.5f, indicators.getValue(active.id).progress)
        assertEquals(EventAccent.UPCOMING, indicators.getValue(next.id).accent)
        assertEquals(CalendarEventStatus.Countdown(Duration.ofMinutes(15)), indicators.getValue(next.id).status)
        assertNull(indicators.getValue(later.id).status)
        assertNull(indicators[allDay.id])
        val unhighlighted = timeline(
            results,
            CalendarDisplay(countdown = false, soonMinutes = 0, highlightOngoing = false),
        ).indicators(results)
        assertEquals(setOf(active.id), unhighlighted.keys)
        assertEquals(0.5f, unhighlighted.getValue(active.id).progress)
        assertEquals(EventAccent.DEFAULT, unhighlighted.getValue(active.id).accent)
    }

    @Test
    fun theSameDayReadsFromFinishedThroughAllDayToFutureEvents() {
        val finished = event("finished", -65)
        val allDay = event("all day", -720, end = 720, allDay = true)
        val ongoing = event("ongoing", -30)
        val next = event("next", 15)
        val results = listOf(next, allDay, ongoing, finished)
        assertEquals(listOf(finished, allDay, ongoing, next), timeline(results).ordered)
    }

    private fun timeline(
        results: List<SearchResult>,
        display: CalendarDisplay = CalendarDisplay(),
    ) = CalendarTimeline(results = results, now = now, showAgenda = true, display = display, zone = ZoneOffset.UTC)

    private fun event(
        id: String,
        start: Long,
        end: Long = start + 60,
        allDay: Boolean = false,
    ) = SearchResult(
        id = id,
        title = id,
        subtitle = "",
        source = SearchSource.CALENDAR,
        score = 1,
        action = ResultAction.Copy(id),
        details = SearchResultDetails.Calendar(
            event = CalendarResultDetails(
                start = now + start * 60_000,
                end = now + end * 60_000,
                allDay = allDay,
                calendarName = "Calendar",
                account = "",
                color = 0,
                location = "",
            ),
        ),
    )
}
