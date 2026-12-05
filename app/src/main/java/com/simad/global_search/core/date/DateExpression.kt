package com.simad.global_search.core.date

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchRanker
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal enum class DateDirection { THIS_YEAR, NEXT, PREVIOUS }

internal object DateExpression {
    private val iso = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
    private val numeric = Regex("""(\d{1,2})[./](\d{1,2})(?:[./](\d{4}))?""")
    private val named = Regex("""(\d{1,2})\s+([\p{L}]+)(?:\s+(\d{4}))?""")
    private val englishNamed = Regex("""([\p{L}]+)\s+(\d{1,2})(?:,?\s+(\d{4}))?""")
    private val spaces = Regex("""\s+""")
    private val months = listOf(
        "january jan янв январь января январе",
        "february feb фев февраль февраля феврале",
        "march mar мар март марта марте",
        "april apr апр апрель апреля апреле",
        "may май мая мае",
        "june jun июн июнь июня июне",
        "july jul июл июль июля июле",
        "august aug авг август августа августе",
        "september sep sept сен сент сентябрь сентября сентябре",
        "october oct окт октябрь октября октябре",
        "november nov ноя ноябрь ноября ноябре",
        "december dec дек декабрь декабря декабре",
    ).flatMapIndexed { index, labels -> labels.split(' ').map { it to index + 1 } }.toMap()
    private val weekdays = listOf(
        "monday понедельник понедельника",
        "tuesday вторник вторника",
        "wednesday среда среду среды",
        "thursday четверг четверга",
        "friday пятница пятницу пятницы",
        "saturday суббота субботу субботы",
        "sunday воскресенье воскресенья",
    ).flatMapIndexed { index, labels -> labels.split(' ').map { it to DayOfWeek.of(index + 1) } }.toMap()

    fun normalize(input: String): String = input
        .trim()
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace(spaces, " ")

    fun parse(
        input: String,
        today: LocalDate,
        direction: DateDirection = DateDirection.THIS_YEAR,
    ): LocalDate? {
        val text = normalize(input)
        when (text) {
            "today", "сегодня" -> return today
            "tomorrow", "завтра" -> return today.plusDays(1)
            "yesterday", "вчера" -> return today.minusDays(1)
            "послезавтра" -> return today.plusDays(2)
            "позавчера" -> return today.minusDays(2)
        }
        val last = text.startsWith("last ") || text.startsWith("прошл")
        val next = text.startsWith("next ") || text.startsWith("следующ")
        val weekday = weekdays[text.substringAfterLast(' ')]
        if (weekday != null && (text in weekdays || last || next || text.startsWith("в ") || text.startsWith("on "))) {
            return when {
                last -> today.with(TemporalAdjusters.previous(weekday))
                next -> today.with(TemporalAdjusters.next(weekday))
                direction == DateDirection.PREVIOUS -> today.with(TemporalAdjusters.previousOrSame(weekday))
                else -> today.with(TemporalAdjusters.nextOrSame(weekday))
            }
        }
        iso.matchEntire(text)?.destructured?.let { (year, month, day) ->
            return create(year.toInt(), month.toInt(), day.toInt())
        }
        val (day, month, year) = numeric.matchEntire(text)?.destructured
            ?: named.matchEntire(text)?.destructured
            ?: englishNamed.matchEntire(text)?.destructured?.let { (month, day, year) ->
                return resolve(day, month, year, today, direction)
            }
            ?: return null
        return resolve(day, month, year, today, direction)
    }

    fun calendarMonth(
        word: String,
        fuzzy: FuzzyMode,
        minimumPrefixLength: Int = 3,
    ): Int? {
        val token = word.trimEnd('.')
        months[token]?.let { return it }
        if (token.length !in minimumPrefixLength..10 || !token.all(Char::isLetter)) return null
        val prefixes = months.filterKeys { it.startsWith(token) }.values.toSet()
        if (prefixes.isNotEmpty()) return prefixes.singleOrNull()
        val minLength = when (fuzzy) {
            FuzzyMode.OFF -> return null
            FuzzyMode.CONSERVATIVE -> 5
            FuzzyMode.NORMAL -> 3
        }
        if (token.length < minLength) return null
        return months
            .asSequence()
            .filter { (name, _) -> name.length >= 3 && kotlin.math.abs(name.length - token.length) <= 1 }
            .filter { (name, _) -> SearchRanker.damerauDistance(token, name) == 1 }
            .map { it.value }
            .toSet()
            .singleOrNull()
    }

    fun hasYear(input: String): Boolean = Regex("""\b\d{4}\b""").containsMatchIn(input)

    private fun resolve(
        day: String,
        month: String,
        year: String,
        today: LocalDate,
        direction: DateDirection,
    ): LocalDate? {
        val monthNumber = month.toIntOrNull() ?: months[month] ?: return null
        val dayNumber = day.toInt()
        if (year.isNotEmpty()) return create(year.toInt(), monthNumber, dayNumber)
        if (direction == DateDirection.THIS_YEAR) return create(today.year, monthNumber, dayNumber)
        val years = if (direction == DateDirection.NEXT) today.year..today.year + 8 else today.year downTo today.year - 8
        for (candidate in years) {
            val date = create(candidate, monthNumber, dayNumber) ?: continue
            if ((direction == DateDirection.NEXT && date >= today) || (direction == DateDirection.PREVIOUS && date <= today)) return date
        }
        return null
    }

    fun create(
        year: Int,
        month: Int,
        day: Int,
    ): LocalDate? = try {
        if (year in 1..9999) LocalDate.of(year, month, day) else null
    } catch (_: DateTimeException) {
        null
    }
}
