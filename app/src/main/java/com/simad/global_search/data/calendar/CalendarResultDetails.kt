package com.simad.global_search.data.calendar

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarResultDetails(
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val calendarName: String,
    val account: String,
    val color: Int,
    val location: String,
) {
    internal fun startTime(zone: ZoneId = ZoneId.systemDefault()) = CalendarTimes.endTime(end = start, allDay = allDay, zone = zone)

    internal fun endTime(zone: ZoneId = ZoneId.systemDefault()) = CalendarTimes.endTime(end = end, allDay = allDay, zone = zone)

    internal fun startDate(zone: ZoneId = ZoneId.systemDefault()) = Instant
        .ofEpochMilli(start)
        .atZone(if (allDay) ZoneOffset.UTC else zone)
        .toLocalDate()
}
