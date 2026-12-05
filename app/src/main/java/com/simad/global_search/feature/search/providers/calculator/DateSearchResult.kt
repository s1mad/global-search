package com.simad.global_search.feature.search.providers.calculator

import android.content.Context
import com.simad.global_search.R
import com.simad.global_search.core.date.DateAnswer
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

internal fun DateAnswer.toResult(
    context: Context,
): SearchResult {
    val (title, copy) = when (this) {
        is DateAnswer.Day -> {
            val locale = context.resources.configuration.locales[0]
            val dateText = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
            dateText to date.toString()
        }

        is DateAnswer.Distance -> {
            val resources = context.resources
            val magnitude = abs(days).toInt()
            val weeks = magnitude / 7
            val remainder = magnitude % 7
            val sign = if (days < 0) "−" else ""
            val total = resources.getQuantityString(R.plurals.date_days, magnitude, magnitude)
            val text = if (inWeeks && weeks > 0) {
                val weekText = resources.getQuantityString(R.plurals.date_weeks, weeks, weeks)
                val duration = if (remainder == 0) {
                    weekText
                } else {
                    val remainingDays = resources.getQuantityString(R.plurals.date_days, remainder, remainder)
                    resources.getString(R.string.date_distance_weeks_and_days, weekText, remainingDays)
                }
                resources.getString(R.string.date_distance_with_total, sign + duration, sign + total)
            } else {
                "$sign$total"
            }
            text to text
        }
    }
    return SearchResult(
        id = "calculator:date",
        title = title,
        subtitle = "",
        source = SearchSource.CALCULATOR,
        score = 9000,
        action = ResultAction.Copy(copy),
    )
}
