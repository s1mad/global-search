package com.simad.global_search.data.calendar

import android.content.ContentUris
import android.content.Context
import android.os.CancellationSignal
import android.provider.CalendarContract
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchDocument
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class CalendarDataSource(private val context: Context) {
    suspend fun readCalendars(): List<DeviceCalendar> {
        val calendars = mutableListOf<DeviceCalendar>()
        context.contentResolver
            .query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.Calendars.OWNER_ACCOUNT,
                ),
                "${CalendarContract.Calendars.VISIBLE}=1",
                null,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            )?.use { cursor ->
                while (cursor.moveToNext() && calendars.size < 1000) {
                    currentCoroutineContext().ensureActive()
                    calendars += DeviceCalendar(
                        id = cursor.getLong(0),
                        name = cursor.getString(1).orEmpty(),
                        account = cursor.getString(2).orEmpty(),
                        color = cursor.getInt(3),
                        accountType = cursor.getString(4).orEmpty(),
                        ownerAccount = cursor.getString(5).orEmpty(),
                    )
                }
            } ?: throw IOException("Calendars query returned no cursor")
        return calendars
    }

    suspend fun readEvents(
        from: Long,
        to: Long,
        selected: Map<Long, DeviceCalendar>,
        matches: (CalendarResultDetails) -> Boolean,
    ): List<IndexedEvent> = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        try {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(
                builder,
                from,
            )
            ContentUris.appendId(
                builder,
                to,
            )
            val results = mutableListOf<IndexedEvent>()
            context.contentResolver
                .query(
                    builder.build(),
                    arrayOf(
                        CalendarContract.Instances.EVENT_ID,
                        CalendarContract.Instances.BEGIN,
                        CalendarContract.Instances.END,
                        CalendarContract.Instances.TITLE,
                        CalendarContract.Instances.ALL_DAY,
                        CalendarContract.Instances.CALENDAR_ID,
                        CalendarContract.Instances.EVENT_LOCATION,
                        CalendarContract.Instances.DESCRIPTION,
                    ),
                    "${CalendarContract.Instances.END}>? AND " +
                        "(${CalendarContract.Instances.STATUS} IS NULL OR " +
                        "${CalendarContract.Instances.STATUS}!=?) AND " +
                        "(${CalendarContract.Instances.SELF_ATTENDEE_STATUS} IS NULL OR " +
                        "${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=?) AND " +
                        "${CalendarContract.Instances.CALENDAR_ID} IN " +
                        "(${selected.keys.joinToString(",") { "?" }})",
                    (
                        listOf(
                            (from).toString(),
                            CalendarContract.Events.STATUS_CANCELED.toString(),
                            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                                .toString(),
                        ) + selected.keys.map { it.toString() }
                    ).toTypedArray(),
                    CalendarContract.Instances.BEGIN + " ASC",
                    signal,
                )?.use { cursor ->
                    while (cursor.moveToNext() && results.size < 1000) {
                        signal.throwIfCanceled()
                        val eventId = cursor.getLong(0)
                        val start = cursor.getLong(1)
                        val end = cursor.getLong(2)
                        val title = cursor.getString(3).orEmpty().ifBlank {
                            context.getString(R.string.calendar_untitled_event)
                        }
                        val calendar = selected[cursor.getLong(5)] ?: continue
                        val location = cursor.getString(6).orEmpty()
                        val details = CalendarResultDetails(
                            start = start,
                            end = end,
                            allDay = cursor.getInt(4) != 0,
                            calendarName = calendar.name,
                            account = calendar.account,
                            color = calendar.color,
                            location = location,
                        )
                        if (!matches(details)) continue
                        results += IndexedEvent(
                            eventId = eventId,
                            title = title,
                            details = details,
                            document = SearchDocument.create(
                                id = "$eventId:$start",
                                labels = listOf(
                                    title,
                                    location,
                                    calendar.name,
                                    calendar.account,
                                    cursor
                                        .getString(
                                            7,
                                        ).orEmpty()
                                        .take(8192),
                                ),
                            ),
                        )
                    }
                } ?: throw IOException("Calendar instances query returned no cursor")
            continuation.resume(results)
        } catch (failure: Exception) {
            continuation.resumeWithException(failure)
        }
    }
}
