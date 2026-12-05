package com.simad.global_search.feature.search.providers.calendar

internal object CalendarEventTerms {
    private val birthday = Regex("""(?<![\p{L}\p{N}])(?:др|д\s*\.\s*р\.?)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)

    fun variants(text: String): List<String> {
        if (!birthday.containsMatchIn(text)) return listOf(text)
        return listOf(text) + listOf("день рождения", "дни рождения", "день рожденья", "birthday").map { birthday.replace(text, it) }
    }
}
