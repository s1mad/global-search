package com.simad.global_search.core.date

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

internal sealed interface DateAnswer {
    data class Day(val date: LocalDate) : DateAnswer

    data class Distance(
        val days: Long,
        val inWeeks: Boolean,
    ) : DateAnswer
}

internal object DateCalculator {
    private val relative = Regex("""(?:(?:сколько|how many) )?(дней|дни|дня|недель|недели|days?|weeks?) (до|с|until|till|to|since) (.+)""")
    private val difference = Regex("""(?:разница между|(?:days? |weeks? )?between|difference between|между) (.+?) (?:и|and) (.+)""")
    private val shift = Regex("""(.+?)\s*([+−-])\s*(\d+\s*[\p{L}].*)""")
    private val dateDifference = Regex("""(.+?)\s+[-−]\s+(.+)""")
    private val weekday = Regex("""(?:день недели|какой день недели|day of the week|weekday|what day of the week)(?: на| is| of| on)? (.+)""")
    private val periodPart = Regex("""(\d+)\s*(день|дн(?:я|ей)|д|недел[яиюь]|нед|месяц(?:а|ев)?|мес|год(?:а|ов)?|лет|days?|weeks?|months?|years?)(?![\p{L}])""")
    private val periodSeparator = Regex("""(?:\s|,|\bи\b|\band\b)*""")

    fun evaluate(
        input: String,
        today: LocalDate,
    ): DateAnswer? {
        val query = DateExpression.normalize(input)
        relative.matchEntire(query)?.destructured?.let { (unit, relation, date) ->
            val since = relation == "с" || relation == "since"
            val target = DateExpression.parse(date, today, if (since) DateDirection.PREVIOUS else DateDirection.NEXT) ?: return null
            val days = if (since) ChronoUnit.DAYS.between(target, today) else ChronoUnit.DAYS.between(today, target)
            return DateAnswer.Distance(days = days, inWeeks = unit.startsWith("недел") || unit.startsWith("week"))
        }
        (difference.matchEntire(query) ?: dateDifference.matchEntire(query))?.destructured?.let { (from, to) ->
            val first = DateExpression.parse(from, today)
            val second = DateExpression.parse(to, today)
            if (first != null && second != null) {
                return DateAnswer.Distance(days = abs(ChronoUnit.DAYS.between(first, second)), inWeeks = query.startsWith("week"))
            }
        }
        weekday.matchEntire(query)?.groupValues?.get(1)?.let {
            return DateExpression.parse(it, today)?.let(DateAnswer::Day)
        }
        for ((prefix, sign) in listOf("через " to 1, "in " to 1)) {
            if (query.startsWith(prefix)) return move(today, query.removePrefix(prefix), sign)
        }
        for (suffix in listOf(" назад", " ago", " from now")) {
            if (query.endsWith(suffix)) return move(today, query.removeSuffix(suffix), if (suffix == " from now") 1 else -1)
        }
        val (from, operator, period) = shift.matchEntire(query)?.destructured ?: return null
        val date = DateExpression.parse(from, today) ?: return null
        return move(date, period, if (operator == "+") 1 else -1)
    }

    private fun move(
        start: LocalDate,
        period: String,
        sign: Int,
    ): DateAnswer.Day? {
        var cursor = 0
        var date = start
        try {
            for (part in periodPart.findAll(period)) {
                if (!periodSeparator.matches(period.substring(cursor, part.range.first))) return null
                val (rawAmount, unit) = part.destructured
                val amount = (rawAmount.toIntOrNull() ?: return null).toLong() * sign
                date = when {
                    unit.startsWith("нед") || unit.startsWith("week") -> date.plusWeeks(amount)
                    unit.startsWith("мес") || unit.startsWith("month") -> date.plusMonths(amount)
                    unit == "лет" || unit.startsWith("год") || unit.startsWith("year") -> date.plusYears(amount)
                    else -> date.plusDays(amount)
                }
                cursor = part.range.last + 1
            }
        } catch (_: DateTimeException) {
            return null
        }
        if (cursor == 0 || period.substring(cursor).isNotBlank() || date.year !in 1..9999) return null
        return DateAnswer.Day(date)
    }
}
