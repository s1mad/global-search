package com.simad.global_search

import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.calendar.CalendarTimes
import com.simad.global_search.data.preferences.calendarIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarTimesTest {
    private fun time(value: String) = Instant.parse(value).toEpochMilli()

    @Test
    fun agendaIncludesEventsEndingAtTheConfiguredLookBackBoundary() {
        val now = time("2026-11-27T00:10:00Z")
        val options = SearchPreferences(calendarDisplay = CalendarDisplay(pastMinutes = 15)).calendarIndex
        val start = options.agendaStart(now)
        val event = CalendarResultDetails(
            start = time("2026-11-26T23:00:00Z"),
            end = time("2026-11-26T23:55:00Z"),
            allDay = false,
            calendarName = "",
            account = "",
            color = 0,
            location = "",
        )
        assertTrue(CalendarTimes.overlaps(event, start, now, ZoneOffset.UTC, includeEndAtStart = true))
        assertFalse(CalendarTimes.overlaps(event, start, now, ZoneOffset.UTC))
        assertFalse(CalendarTimes.overlaps(event.copy(end = start - 1), start, now, ZoneOffset.UTC, includeEndAtStart = true))
    }

    private fun allDay(
        end: String,
        zone: String,
    ) = CalendarTimes.endTime(
        time(end),
        true,
        ZoneId.of(zone),
    )

    @Test
    fun allDayDateUsesLocalMidnightAcrossTheDateBoundary() {
        assertEquals(
            time("2026-10-04T15:00:00Z"),
            allDay(
                "2026-10-05T00:00:00Z",
                "Asia/Tokyo",
            ),
        )
        assertEquals(
            time("2026-10-05T07:00:00Z"),
            allDay(
                "2026-10-05T00:00:00Z",
                "America/Los_Angeles",
            ),
        )
        assertEquals(
            time("2026-10-04T18:30:00Z"),
            allDay(
                "2026-10-05T00:00:00Z",
                "Asia/Kolkata",
            ),
        )
        assertEquals(
            time("2026-10-04T10:00:00Z"),
            allDay(
                "2026-10-05T00:00:00Z",
                "Pacific/Kiritimati",
            ),
        )
    }

    @Test
    fun springDstDayHasTwentyThreeHoursBetweenLocalMidnights() {
        val before = allDay(
            "2024-03-10T00:00:00Z",
            "America/New_York",
        )
        val after = allDay(
            "2024-03-11T00:00:00Z",
            "America/New_York",
        )
        assertEquals(
            time("2024-03-10T05:00:00Z"),
            before,
        )
        assertEquals(
            time("2024-03-11T04:00:00Z"),
            after,
        )
        assertEquals(
            23 * 3_600_000L,
            after - before,
        )
    }

    @Test
    fun autumnDstDayHasTwentyFiveHoursBetweenLocalMidnights() {
        val before = allDay(
            "2024-11-03T00:00:00Z",
            "America/New_York",
        )
        val after = allDay(
            "2024-11-04T00:00:00Z",
            "America/New_York",
        )
        assertEquals(
            time("2024-11-03T04:00:00Z"),
            before,
        )
        assertEquals(
            time("2024-11-04T05:00:00Z"),
            after,
        )
        assertEquals(
            25 * 3_600_000L,
            after - before,
        )
    }

    @Test
    fun ordinaryTimedEventsKeepTheirExactTimestampInEveryZone() {
        for (zone in listOf(
            "UTC",
            "America/New_York",
            "Asia/Tokyo",
            "Asia/Kolkata",
            "Pacific/Kiritimati",
        )) {
            for (value in listOf(
                0L,
                -1L,
                time("2024-03-10T07:30:45.123Z"),
                time("2024-11-03T06:30:45.123Z"),
            )) {
                assertEquals(
                    "$zone $value",
                    value,
                    CalendarTimes.endTime(
                        value,
                        false,
                        ZoneId.of(zone),
                    ),
                )
            }
        }
    }

    @Test
    fun leapDayAndYearBoundaryPreserveTheCalendarDate() {
        assertEquals(
            time("2024-02-28T21:00:00Z"),
            allDay(
                "2024-02-29T00:00:00Z",
                "Europe/Moscow",
            ),
        )
        assertEquals(
            time("2024-12-31T21:00:00Z"),
            allDay(
                "2025-01-01T00:00:00Z",
                "Europe/Moscow",
            ),
        )
        assertEquals(
            time("2024-02-29T00:00:00Z"),
            allDay(
                "2024-02-29T00:00:00Z",
                "UTC",
            ),
        )
    }
}
