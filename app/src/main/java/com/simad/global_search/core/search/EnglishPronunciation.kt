package com.simad.global_search.core.search

internal object EnglishPronunciation {
    private val rules = listOf(
        Regex("ea") to "i",
        Regex("igh") to "ay",
        Regex("(?<![aeiouq])u(?=[bcdfghjklmnpstvwxz](?![aeiou]))") to "a",
        Regex("ck|c(?![ehiy])") to "k",
        Regex("i(?=[bcdfgklmnprstvz][lr]?[aou])") to "ay",
        Regex("wh?a(?![aeiou])") to "vo",
        Regex("fy(?=[0-9]|$)") to "fay",
        Regex("(?<=[bcdfgkpt]l)e(?=[0-9]|$)") to "",
    )
    private val vowelSounds = mapOf("ee" to "i", "oo" to "u", "ai" to "ey", "ou" to "au")
    private val vowelPairs = Regex(vowelSounds.keys.joinToString("|"))
    private val consonants = Regex("ph|wh?|([fpst])\\1")
    private val consonantSounds = mapOf("ph" to "f", "wh" to "v", "w" to "v")
    private val finalSilentE = Regex("([aiou])([bdfgklmnprstvz])e(?=[0-9]|$)")
    private val longVowels = mapOf("a" to "ey", "i" to "ay", "o" to "ou", "u" to "yu")

    fun variants(word: String): Set<String> {
        if (word.any { it !in 'a'..'z' && it !in '0'..'9' }) return setOf(word)
        return rules
            .fold(setOf(word)) { variants, (pattern, replacement) ->
                variants.withAlternatives { pattern.replace(it, replacement) }
            }.withAlternatives { spelling ->
                consonants.replace(spelling) { consonantSounds[it.value] ?: it.value.take(1) }
            }.withAlternatives { spelling ->
                vowelPairs.replace(spelling) { vowelSounds.getValue(it.value) }
            }.withAlternatives { spelling ->
                finalSilentE.replace(spelling) { longVowels.getValue(it.groupValues[1]) + it.groupValues[2] }
            }
    }

    private fun Set<String>.withAlternatives(transform: (String) -> String): Set<String> = this + map(transform)
}
