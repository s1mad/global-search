package com.simad.global_search.data.preferences

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import java.time.Duration

internal data class CalendarIndexOptions(
    val enabled: Boolean,
    val calendarIds: Set<Long>?,
    val calendarDays: Int,
    val pastHours: Int,
) {
    fun agendaStart(now: Long): Long = now - Duration.ofHours(pastHours.toLong()).toMillis()
}

internal val SearchPreferences.calendarIndex: CalendarIndexOptions
    get() = CalendarIndexOptions(
        enabled = SearchSource.CALENDAR in enabled,
        calendarIds = calendarIds,
        calendarDays = calendarDays,
        pastHours = calendarDisplay.pastHours,
    )

internal data class FileIndexOptions(
    val enabled: Boolean,
    val folders: List<String>,
    val fileContents: Boolean,
    val mode: FileAccessMode,
)

internal val SearchPreferences.fileIndex: FileIndexOptions
    get() = FileIndexOptions(
        enabled = SearchSource.FILES in enabled,
        folders = folders,
        fileContents = fileContents,
        mode = fileAccessMode,
    )

internal data class CurrencyOptions(
    val source: RateSource,
    val pair: CurrencyPair,
    val quickConversionEnabled: Boolean,
)

internal val SearchPreferences.currencyOptions: CurrencyOptions
    get() = CurrencyOptions(source = rateSource, pair = quickCurrencyPair, quickConversionEnabled = quickCurrencyEnabled)
