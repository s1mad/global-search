package com.simad.global_search.data.device

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.calendar.DeviceCalendar

data class DeviceData(
    val apps: List<AppEntry> = emptyList(),
    val calendars: List<DeviceCalendar> = emptyList(),
    val permissions: DevicePermissions = DevicePermissions(),
    val status: SourceStatus = SourceStatus(),
    val calendarTime: Long = 0,
    val accessDecisions: Map<SearchSource, SearchAccessDecision> = emptyMap(),
) {
    internal val appsByComponent by lazy { apps.associateBy { it.component } }
}
