package com.simad.global_search.data.calendar

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

object CalendarTimes {
    internal fun overlaps(
        event: CalendarResultDetails,
        start: Long,
        end: Long,
        zone: ZoneId,
        includeEndAtStart: Boolean = false,
    ): Boolean {
        val began = endTime(end = event.start, allDay = event.allDay, zone = zone)
        val ended = endTime(end = event.end, allDay = event.allDay, zone = zone)
        return began < end && (ended > start || (ended == start && (began == ended || includeEndAtStart)))
    }

    fun endTime(
        end: Long,
        allDay: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = if (allDay) {
        Instant
            .ofEpochMilli(end)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
    } else {
        end
    }
}
