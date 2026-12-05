package com.simad.global_search.data.calendar

import com.simad.global_search.core.search.SearchDocument

data class IndexedEvent(
    val eventId: Long,
    val title: String,
    val details: CalendarResultDetails,
    val document: SearchDocument,
) {
    val id
        get() = "calendar:$eventId:${details.start}"
}
