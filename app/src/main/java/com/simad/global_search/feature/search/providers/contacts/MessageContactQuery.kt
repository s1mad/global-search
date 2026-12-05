package com.simad.global_search.feature.search.providers.contacts

import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchNormalizer

internal object MessageContactQuery {
    private val command = Regex("""(?:написать|message)\s+(.+)""", RegexOption.IGNORE_CASE)
    private val nameWord = Regex("""[\p{L}]+""")

    fun target(input: String): String? = command
        .matchEntire(input.trim())
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?.takeIf(String::isNotBlank)

    fun names(name: String): List<NormalizedTerm> {
        val variants = listOf(
            name,
            nameWord.replace(name) { word -> nominative(word.value, secondVariant = false) },
            nameWord.replace(name) { word -> nominative(word.value, secondVariant = true) },
        )
        return variants.distinct().map(SearchNormalizer::normalize)
    }

    private fun nominative(
        word: String,
        secondVariant: Boolean,
    ): String {
        if (word.length < 3) return word
        val stem = word.dropLast(1)
        return when (word.last().lowercaseChar()) {
            'е' -> stem + if (secondVariant) "я" else "а"
            'и' -> stem + if (secondVariant) "ь" else "я"
            'ю' -> stem + if (secondVariant) "ь" else "й"
            'у' -> if (secondVariant) stem + "а" else stem
            else -> word
        }
    }
}
