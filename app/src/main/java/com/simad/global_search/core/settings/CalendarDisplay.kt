package com.simad.global_search.core.settings

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class CalendarColorSource(
    @StringRes internal val title: Int,
) {
    ANDROID_CALENDAR(R.string.calendar_colors_android),
    APP_THEME(R.string.calendar_colors_theme),
}

@Serializable
data class CalendarDisplay(
    val allToday: Boolean = true,
    val pastMinutes: Int = 60,
    val countdown: Boolean = true,
    val soonMinutes: Int = 60,
    val highlightOngoing: Boolean = true,
    val showProgress: Boolean = true,
    val showCalendarName: Boolean = true,
    val colorSource: CalendarColorSource = CalendarColorSource.ANDROID_CALENDAR,
    val countdownHours: Int = 1,
) {
    companion object {
        internal val horizonOptions = listOf(7, 30, 90)
        internal val horizonRange = 1..90
        internal val upcomingCountRange = 1..5
        internal val pastMinutePresets = listOf(0, 15, 30, 60, 120, 180, 360, 720, 1440)
        internal val pastMinuteRange = 0..43_200
        internal val soonOptions = listOf(0, 15, 30, 60, 120)
        internal val soonRange = soonOptions.first()..soonOptions.last()
        internal val countdownHourOptions = listOf(1, 3, 6, 12, 24, 48)
        internal val countdownHourRange = countdownHourOptions.first()..countdownHourOptions.last()
    }
}
