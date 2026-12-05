package com.simad.global_search.feature.search.providers.calendar

import com.simad.global_search.core.date.DateDirection
import com.simad.global_search.core.date.DateExpression
import com.simad.global_search.core.search.FuzzyMode
import java.time.LocalDate
import java.time.YearMonth

internal data class CalendarDateQuery(
    val text: String,
    val start: LocalDate,
    val end: LocalDate,
    val dayFragment: String? = null,
    val exactDay: Int? = null,
) {
    fun dates(): Sequence<LocalDate> = generateSequence(start) { day ->
        if (day < end) day.plusDays(1) else null
    }.filter { day ->
        (exactDay == null || day.dayOfMonth == exactDay) &&
            (dayFragment == null || day.dayOfMonth.toString().contains(dayFragment))
    }

    companion object {
        private val range = Regex("""(?:(.+?) )?(?:с|from) (.+?) (?:по|до|to|through) (.+)""")
        private val calendarWords = setOf("встречи", "события", "мероприятия", "календарь", "meetings", "events", "calendar")
        private val pastPrefixes = listOf("что было ", "what happened ", "what was ", "что проходило ")

        private val connectors = setOf("в", "на", "за", "on", "in", "during")
        private val namedDay = Regex("""(?:(\d{1,2}) ([\p{L}]+\.?)|([\p{L}]+\.?) (\d{1,2}))(?:,? (\d{4}))?""")
        private val monthAndYear = Regex("""([\p{L}]+\.?)(?: (\d{4}))?""")
        private val numericMonthPrefix = Regex("""(\d{1,2})[./]""")

        fun parse(
            input: String,
            today: LocalDate,
            fuzzy: FuzzyMode = FuzzyMode.NORMAL,
        ): CalendarDateQuery? {
            val normalized = DateExpression.normalize(input)
            val pastPrefix = pastPrefixes.firstOrNull(normalized::startsWith)
            val query = (pastPrefix?.let(normalized::removePrefix) ?: normalized)
                .replace(Regex("""^(?:календарь|calendar)\s*:\s*"""), "")
            val direction = if (pastPrefix != null) DateDirection.PREVIOUS else DateDirection.THIS_YEAR
            range.matchEntire(query)?.destructured?.let { (label, from, to) ->
                val last = day(to, today, direction, fuzzy) ?: return null
                val first = day(from, last, direction, fuzzy)
                    ?: from.toIntOrNull()?.let { DateExpression.create(last.year, last.monthValue, it) }
                    ?: return null
                val end = if (last < first && !DateExpression.hasYear(to) && from.toIntOrNull() == null) last.plusYears(1) else last
                if (end < first) return null
                return CalendarDateQuery(text = label.takeUnless(calendarWords::contains).orEmpty(), start = first, end = end)
            }
            val terms = query.split(' ')
            val singleDay = query.toIntOrNull()
            val year = YearMonth.of(today.year, 1)
            if (query.length in 1..2 && singleDay != null && singleDay in 1..31) {
                return CalendarDateQuery(
                    text = "",
                    start = year.atDay(1),
                    end = year.plusMonths(11).atEndOfMonth(),
                    dayFragment = query.takeUnless { it.startsWith('0') },
                    exactDay = singleDay.takeIf { query.startsWith('0') },
                )
            }
            DateExpression.parse(query, today, direction)?.let { date ->
                if (query.count { it == ' ' } <= 1 || namedDay.matches(query)) return CalendarDateQuery("", date, date)
            }
            numericMonthPrefix.matchEntire(query)?.let { match ->
                val day = match.groupValues[1].toInt()
                if (day !in 1..31) return null
                return CalendarDateQuery("", year.atDay(1), year.plusMonths(11).atEndOfMonth(), exactDay = day)
            }
            namedDay.matchEntire(query)?.let { match ->
                val word = match.groupValues[2].ifEmpty { match.groupValues[3] }
                if (DateExpression.calendarMonth(word = word, fuzzy = fuzzy, minimumPrefixLength = 1) != null && day(query, today, direction, fuzzy) == null) return null
            }
            val phrases = (minOf(terms.size, 4) downTo 1).flatMap { length ->
                (0..terms.size - length).map { start -> start until start + length }
            }
            for (indices in phrases) {
                val phrase = terms.slice(indices).joinToString(" ")
                val date = day(phrase, today, direction, fuzzy)
                val period = if (date == null) month(phrase, today, fuzzy) else null
                if (date == null && period == null) continue
                val before = terms.take(indices.first).dropLastWhile { it in connectors }
                val after = terms.drop(indices.last + 1)
                val text = (before + after).joinToString(" ").takeUnless(calendarWords::contains).orEmpty()
                return CalendarDateQuery(
                    text = text,
                    start = date ?: requireNotNull(period).atDay(1),
                    end = date ?: requireNotNull(period).atEndOfMonth(),
                )
            }
            return null
        }

        private fun month(
            input: String,
            today: LocalDate,
            fuzzy: FuzzyMode,
        ): YearMonth? {
            val (word, year) = monthAndYear.matchEntire(input)?.destructured ?: return null
            val number = DateExpression.calendarMonth(word = word, fuzzy = fuzzy) ?: return null
            val resolvedYear = year.toIntOrNull() ?: today.year
            return resolvedYear.takeIf { it in 1..9999 }?.let { YearMonth.of(it, number) }
        }

        private fun day(
            input: String,
            today: LocalDate,
            direction: DateDirection,
            fuzzy: FuzzyMode,
        ): LocalDate? {
            if (input.count { it == ' ' } <= 1 || namedDay.matches(input)) {
                DateExpression.parse(input, today, direction)?.let { return it }
            }
            val (dayFirst, monthFirst, monthSecond, daySecond, year) = namedDay.matchEntire(input)?.destructured ?: return null
            val month = DateExpression.calendarMonth(word = monthFirst.ifEmpty { monthSecond }, fuzzy = fuzzy, minimumPrefixLength = 1)
                ?: return null
            val numeric = "${dayFirst.ifEmpty { daySecond }}.$month" + if (year.isEmpty()) "" else ".$year"
            return DateExpression.parse(numeric, today, direction)
        }
    }
}
