package com.simad.global_search

import com.simad.global_search.core.date.DateAnswer
import com.simad.global_search.core.date.DateCalculator
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.calendar.CalendarTimes
import com.simad.global_search.feature.search.providers.calendar.CalendarDateQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DateSearchTest {
    @Test
    fun countsToNextOccurrenceAndFromPreviousOccurrence() {
        val today = LocalDate.of(2026, 12, 31)
        assertEquals(DateAnswer.Distance(1, false), DateCalculator.evaluate("сколько дней до 1 января", today))
        assertEquals(DateAnswer.Distance(2, false), DateCalculator.evaluate("дней с 29 декабря", today))
        assertEquals(DateAnswer.Distance(15, true), DateCalculator.evaluate("how many weeks until January 15", today))
        assertEquals(DateAnswer.Distance(3, false), DateCalculator.evaluate("разница между 30.12.2026 и 02.01.2027", today))
    }

    @Test
    fun handlesLeapDaysAndCalendarPeriods() {
        val today = LocalDate.of(2027, 1, 31)
        assertEquals(DateAnswer.Day(LocalDate.of(2027, 3, 10)), DateCalculator.evaluate("через 1 месяц 10 дней", today))
        assertEquals(DateAnswer.Day(LocalDate.of(2027, 5, 22)), DateCalculator.evaluate("01.05.2027 + 3 недели", today))
        assertEquals(DateAnswer.Day(LocalDate.of(2024, 2, 29)), DateCalculator.evaluate("2024-03-31 - 1 month", today))
        assertEquals(DateAnswer.Distance(394, false), DateCalculator.evaluate("дней до 29 февраля", today))
        assertNull(DateCalculator.evaluate("31.02.2027 + 1 день", today))
    }

    @Test
    fun leavesOrdinaryMathToTheCalculator() {
        listOf("12.05 * 2", "6/8", "2027 - 5 - 1", "42 + 18", "100 000 / 2").forEach {
            assertNull(it, DateCalculator.evaluate(it, LocalDate.of(2026, 11, 26)))
        }
    }

    @Test
    fun parsesEventRangesAndKeepsUserSearchTerms() {
        val today = LocalDate.of(2026, 11, 26)
        val tomorrow = today.plusDays(1)
        assertEquals(CalendarDateQuery("", tomorrow, tomorrow), CalendarDateQuery.parse("встречи завтра", today))
        val friday = LocalDate.of(2026, 11, 20)
        assertEquals(CalendarDateQuery("", friday, friday), CalendarDateQuery.parse("что было в пятницу", today))
        assertEquals(
            CalendarDateQuery("проект", LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 15)),
            CalendarDateQuery.parse("проект с 10 по 15 мая", today),
        )
        assertEquals(
            CalendarDateQuery("", LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 2)),
            CalendarDateQuery.parse("events from 30 December to January 2", today),
        )
    }

    @Test
    fun recognizesPartialAndMisspelledMonthsWithTextOnEitherSide() {
        val today = LocalDate.of(2026, 11, 26)
        val eighth = LocalDate.of(2026, 12, 8)
        assertEquals(CalendarDateQuery("", eighth, eighth), CalendarDateQuery.parse("8 дек", today))
        assertEquals(CalendarDateQuery("", eighth, eighth), CalendarDateQuery.parse("8 де", today))
        assertEquals(CalendarDateQuery("sync", eighth, eighth), CalendarDateQuery.parse("sync on 8 dec.", today))
        assertEquals(CalendarDateQuery("sync", eighth, eighth), CalendarDateQuery.parse("8 дке sync", today))
        assertNull(CalendarDateQuery.parse("8 дке sync", today, FuzzyMode.OFF))
        assertNull(CalendarDateQuery.parse("31 фев", today))
        val december = CalendarDateQuery("др", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertEquals(december, CalendarDateQuery.parse("декабрь др", today))
        assertEquals(december, CalendarDateQuery.parse("др в декабре", today))
        assertEquals(
            CalendarDateQuery("день рождения", LocalDate.of(2027, 12, 1), LocalDate.of(2027, 12, 31)),
            CalendarDateQuery.parse("день рождения в декабре 2027", today),
        )
        assertNull(CalendarDateQuery.parse("release 8 ready", today))
    }

    @Test
    fun matchesDayFragmentsAcrossTheCalendarYear() {
        val today = LocalDate.of(2026, 11, 26)
        val dates = requireNotNull(CalendarDateQuery.parse("8", today)).dates().toList()
        assertEquals(listOf(8, 18, 28), dates.filter { it.monthValue == 12 }.map { it.dayOfMonth })
        assertEquals(36, dates.size)
        val exact = requireNotNull(CalendarDateQuery.parse("8.", today)).dates().toList()
        assertEquals(List(12) { 8 }, exact.map { it.dayOfMonth })
    }

    @Test
    fun filtersAllDayEventsByLocalDatesRatherThanUtcInstants() {
        val zone = ZoneId.of("America/New_York")
        val day = LocalDate.of(2024, 3, 10)
        val event = CalendarResultDetails(
            start = Instant.parse("2024-03-10T00:00:00Z").toEpochMilli(),
            end = Instant.parse("2024-03-11T00:00:00Z").toEpochMilli(),
            allDay = true,
            calendarName = "Test",
            account = "",
            color = 0,
            location = "",
        )
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        assertTrue(CalendarTimes.overlaps(event = event, start = start, end = end, zone = zone))
        assertFalse(CalendarTimes.overlaps(event = event, start = end, end = end + 86_400_000, zone = zone))
        assertFalse(CalendarTimes.overlaps(event = event, start = start - 86_400_000, end = start, zone = zone))
    }
}
