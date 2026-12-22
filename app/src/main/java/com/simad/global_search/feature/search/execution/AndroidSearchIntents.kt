package com.simad.global_search.feature.search.execution

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract.Contacts
import androidx.core.net.toUri
import com.simad.global_search.feature.search.model.ResultAction

internal fun ResultAction.externalIntent(): Intent? = when (this) {
    is ResultAction.OpenUrl -> Intent(Intent.ACTION_VIEW, url.toUri())

    is ResultAction.OpenDocument -> Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri.toUri(), mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    is ResultAction.OpenCalendarEvent -> Intent(
        Intent.ACTION_VIEW,
        ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
    ).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)

    is ResultAction.OpenSystemScreen -> Intent(action)

    is ResultAction.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)

    is ResultAction.ShowPlace -> Intent(Intent.ACTION_VIEW, "geo:0,0?q=${Uri.encode(query)}".toUri())

    is ResultAction.OpenContact -> Intent(
        Intent.ACTION_VIEW,
        lookupKey?.let { Contacts.getLookupUri(id, it) } ?: ContentUris.withAppendedId(Contacts.CONTENT_URI, id),
    )

    is ResultAction.Dial -> numbers.singleOrNull()?.let { Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it, null)) }

    else -> null
}
