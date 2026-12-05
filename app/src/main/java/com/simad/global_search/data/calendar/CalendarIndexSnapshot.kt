package com.simad.global_search.data.calendar

import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.preferences.CalendarIndexOptions

internal data class CalendarEventBatch(
    val events: List<IndexedEvent> = emptyList(),
    val issue: IndexIssue? = null,
)

internal data class CalendarIndexSnapshot(
    val options: CalendarIndexOptions? = null,
    val granted: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Map<Long, DeviceCalendar> = emptyMap(),
    val upcoming: CalendarEventBatch = CalendarEventBatch(),
    val ready: Boolean = false,
    val generation: Long = 0,
    val revision: Long = 0,
) {
    fun acceptsRangeFrom(snapshot: CalendarIndexSnapshot): Boolean = ready && snapshot.generation == generation && snapshot.revision == revision

    fun withScope(
        options: CalendarIndexOptions,
        granted: Boolean,
    ): CalendarIndexSnapshot {
        if (this.options == options && this.granted == granted) return this
        return CalendarIndexSnapshot(
            options = options,
            granted = granted,
            calendars = calendars.takeIf { granted }.orEmpty(),
            ready = !granted || !options.enabled,
            generation = generation + 1,
            revision = revision + 1,
        )
    }
}
