package com.simad.global_search.feature.search.ui.presentation

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.feature.search.presentation.CalendarEventStatus
import java.time.Duration

@Composable
internal fun calendarTimeLabel(
    event: CalendarResultDetails,
    calendarName: String?,
): String {
    val time = if (event.allDay) {
        stringResource(R.string.all_day)
    } else {
        DateUtils.formatDateRange(
            LocalContext.current,
            event.start,
            event.end.coerceAtLeast(event.start),
            DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
        )
    }
    return calendarName?.let { stringResource(R.string.calendar_result_time_and_name, time, it) } ?: time
}

@Composable
internal fun CalendarEventStatus.label(): String {
    val untilStart = this is CalendarEventStatus.Countdown
    val wholeMinutes = if (untilStart) duration.minusMillis(1).toMinutes() + 1 else duration.toMinutes()
    val rounded = Duration.ofMinutes(wholeMinutes)
    val hours = rounded.toHours().toInt()
    val minutes = rounded.minusHours(hours.toLong()).toMinutes().toInt()
    return when (this) {
        is CalendarEventStatus.Countdown -> when {
            hours == 0 -> pluralStringResource(R.plurals.calendar_countdown_minutes, minutes, minutes)
            minutes == 0 -> pluralStringResource(R.plurals.calendar_countdown_hours, hours, hours)
            else -> stringResource(R.string.calendar_countdown_hours_minutes, hours, minutes)
        }

        is CalendarEventStatus.Finished -> when {
            wholeMinutes == 0L -> stringResource(R.string.calendar_finished_just_now)
            hours == 0 -> stringResource(R.string.calendar_finished_minutes, minutes)
            minutes == 0 -> stringResource(R.string.calendar_finished_hours, hours)
            else -> stringResource(R.string.calendar_finished_hours_minutes, hours, minutes)
        }
    }
}
