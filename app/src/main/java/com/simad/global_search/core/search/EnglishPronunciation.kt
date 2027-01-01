package com.simad.global_search.core.search

internal object EnglishPronunciation {
    private val rules = listOf(
        Regex("ea") to "i",
        Regex("igh") to "ay",
        Regex("(?<![aeiouq])u(?=[bcdfghjklmnpstvwxz](?![aeiou]))") to "a",
        Regex("ck|c(?![ehiy])") to "k",
        Regex("i(?=[bcdfgklmnprstvz][lr]?[aou])") to "ay",
    )

    fun variants(word: String): Set<String> {
        if (word.any { it !in 'a'..'z' }) return setOf(word)
        return rules.fold(setOf(word)) { variants, (pattern, replacement) ->
            variants + variants.map { pattern.replace(it, replacement) }
        }
    }
}
