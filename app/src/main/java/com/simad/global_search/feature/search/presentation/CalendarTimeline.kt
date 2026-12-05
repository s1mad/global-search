package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.data.calendar.CalendarTimes
import com.simad.global_search.feature.search.model.SearchResult
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

internal enum class EventAccent { DEFAULT, UPCOMING, ONGOING }

private enum class EventOrder { FINISHED, ALL_DAY, TIMED }

internal sealed interface CalendarEventStatus {
    val duration: Duration

    data class Countdown(override val duration: Duration) : CalendarEventStatus

    data class Finished(override val duration: Duration) : CalendarEventStatus
}

internal data class CalendarIndicator(
    val accent: EventAccent = EventAccent.DEFAULT,
    val status: CalendarEventStatus? = null,
    val progress: Float? = null,
)

internal class CalendarTimeline(
    private val results: List<SearchResult>,
    private val now: Long,
    private val showAgenda: Boolean,
    private val display: CalendarDisplay,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    private val startsToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val startsTomorrow = today
        .plusDays(1)
        .atStartOfDay(zone)
        .toInstant()
        .toEpochMilli()
    private val pastWindow = Duration.ofHours(display.pastHours.toLong()).toMillis()

    private val byDate = compareBy<SearchResult> { it.calendar?.startDate(zone) }
        .thenBy { result ->
            when {
                finished(result) -> EventOrder.FINISHED
                result.calendar?.allDay == true -> EventOrder.ALL_DAY
                else -> EventOrder.TIMED
            }
        }.thenBy { if (finished(it)) it.calendar?.endTime(zone) else it.calendar?.start }

    val ordered = results.sortedWith(byDate)

    private fun finished(result: SearchResult) = now > 0 && (result.calendar?.endTime(zone) ?: Long.MAX_VALUE) <= now

    fun preview(limit: Int): List<SearchResult> {
        if (!showAgenda) return results.take(limit).sortedWith(byDate)
        val selected = mutableSetOf<String>()
        if (display.allToday && now > 0) {
            ordered.filterToToday(selected)
        }
        val remaining = (limit - selected.size).coerceAtLeast(0)
        ordered
            .asSequence()
            .filterNot { it.id in selected || finished(it) }
            .take(remaining)
            .forEach { selected.add(it.id) }
        if (display.pastHours > 0) {
            val finished = ordered
                .filter { result ->
                    result.calendar?.endTime(zone)?.let { now - it in 0..pastWindow } == true
                }.sortedByDescending { it.calendar?.endTime(zone) }
            finished.firstOrNull()?.let { selected.add(it.id) }
            finished
                .asSequence()
                .filterNot { it.id in selected }
                .take((limit - selected.size).coerceAtLeast(0))
                .forEach { selected.add(it.id) }
        }
        return ordered.filter { it.id in selected }
    }

    private fun List<SearchResult>.filterToToday(selected: MutableSet<String>) {
        forEach { result ->
            if (result.calendar?.let { CalendarTimes.overlaps(event = it, start = startsToday, end = startsTomorrow, zone = zone) } == true) {
                selected.add(result.id)
            }
        }
    }

    fun indicators(visible: List<SearchResult>): Map<String, CalendarIndicator> {
        if (now <= 0) return emptyMap()
        val countdownWindow = Duration.ofHours(display.countdownHours.toLong()).toMillis()
        val soonWindow = Duration.ofMinutes(display.soonMinutes.toLong()).toMillis()
        val nearest = if (showAgenda && display.countdown) {
            visible.firstOrNull { result ->
                result.calendar?.let { !it.allDay && it.start - now in 1..countdownWindow } == true
            }
        } else {
            null
        }
        return buildMap {
            visible.forEach { result ->
                val event = result.calendar ?: return@forEach
                val start = event.startTime(zone)
                val end = event.endTime(zone)
                val ongoing = now in start..<end
                val untilStart = start - now
                val timedOngoing = showAgenda && ongoing && !event.allDay
                val accent = when {
                    timedOngoing && display.highlightOngoing -> EventAccent.ONGOING
                    showAgenda && !event.allDay && untilStart in 1..soonWindow -> EventAccent.UPCOMING
                    else -> EventAccent.DEFAULT
                }
                val progress = if (timedOngoing && display.showProgress) (now - start).toFloat() / (end - start) else null
                val elapsed = now - end
                val status = when {
                    result == nearest -> CalendarEventStatus.Countdown(Duration.ofMillis(untilStart))
                    pastWindow > 0 && !event.allDay && elapsed in 0..pastWindow -> CalendarEventStatus.Finished(Duration.ofMillis(elapsed))
                    else -> null
                }
                if (accent != EventAccent.DEFAULT || status != null || progress != null) {
                    put(
                        result.id,
                        CalendarIndicator(
                            accent = accent,
                            status = status,
                            progress = progress,
                        ),
                    )
                }
            }
        }
    }
}
