package com.simad.global_search.data.calendar

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContextWrapper
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

@SdkSuppress(minSdkVersion = 29)
class CalendarDataSourceTest {
    @Test
    fun readsSelectedEventsWithRangeAndMapsTheirDetails() = runBlocking {
        val provider = RecordingProvider()
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = ContentResolver.wrap(provider)
        val context = object : ContextWrapper(base) {
            override fun getContentResolver(): ContentResolver = resolver
        }
        val calendar = DeviceCalendar(7, "Work", "account", 42)

        val events = CalendarDataSource(context).readEvents(
            from = 100,
            to = 500,
            selected = linkedMapOf(7L to calendar, 11L to DeviceCalendar(11, "Other", "other", 3)),
        ) { it.location != "Excluded" }

        assertEquals("content://com.android.calendar/instances/when/100/500", provider.uri.toString())
        assertEquals(
            "end>? AND (eventStatus IS NULL OR eventStatus!=?) AND " +
                "(selfAttendeeStatus IS NULL OR selfAttendeeStatus!=?) AND calendar_id IN (?,?)",
            provider.selection,
        )
        assertArrayEquals(arrayOf("100", "2", "2", "7", "11"), provider.selectionArgs)
        assertEquals("begin ASC", provider.sortOrder)
        assertArrayEquals(
            arrayOf("event_id", "begin", "end", "title", "allDay", "calendar_id", "eventLocation", "description"),
            provider.projection,
        )
        assertEquals(1, events.size)
        assertEquals(123L, events.single().eventId)
        assertEquals(base.getString(R.string.calendar_untitled_event), events.single().title)
        assertEquals(
            CalendarResultDetails(150, 200, true, "Work", "account", 42, "Office"),
            events.single().details,
        )
        assertEquals("calendar:123:150", events.single().id)
    }

    private class RecordingProvider : ContentProvider() {
        var uri: Uri? = null
        var projection: Array<out String>? = null
        var selection: String? = null
        var selectionArgs: Array<out String>? = null
        var sortOrder: String? = null

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            this.uri = uri
            this.projection = projection
            this.selection = selection
            this.selectionArgs = selectionArgs
            this.sortOrder = sortOrder
            return MatrixCursor(requireNotNull(projection)).apply {
                addRow(arrayOf<Any>(123L, 150L, 200L, "", 1, 7L, "Office", "description"))
                addRow(arrayOf<Any>(124L, 160L, 210L, "Filtered", 0, 7L, "Excluded", ""))
                addRow(arrayOf<Any>(125L, 170L, 220L, "Unknown", 0, 99L, "Office", ""))
            }
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = throw UnsupportedOperationException()

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = throw UnsupportedOperationException()

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = throw UnsupportedOperationException()
    }
}
