package com.simad.global_search.core.search

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchDocument

object SearchRanker {
    fun score(
        document: SearchDocument,
        query: NormalizedTerm,
        options: MatchOptions = MatchOptions(),
    ): Int {
        if (query.normalized.isBlank()) return 0
        return maxOf(
            document.labels.maxOfOrNull {
                match(
                    it,
                    query,
                    options,
                    false,
                )
            } ?: 0,
            document.aliases.maxOfOrNull {
                match(
                    it,
                    query,
                    options,
                    true,
                )
            } ?: 0,
            document.packageTerms.maxOfOrNull {
                (
                    minOf(
                        6400,
                        match(
                            it,
                            query,
                            options,
                            false,
                        ) - 300,
                    )
                ).coerceAtLeast(0)
            }
                ?: 0,
            pronunciationScore(document = document, query = query, options = options),
        )
    }

    private fun pronunciationScore(
        document: SearchDocument,
        query: NormalizedTerm,
        options: MatchOptions,
    ): Int {
        if (document.englishPronunciations.isEmpty() || !options.transliteration ||
            query.normalized.length < 3 || query.normalized.none { it in 'а'..'я' }
        ) {
            return 0
        }
        val matches = query.transliterations.any { variant ->
            val words = variant.split(' ')
            document.englishPronunciations.any { label ->
                words.all { word ->
                    label.any { spellings ->
                        word in spellings || (word.length >= 4 && spellings.any { it.startsWith(word) })
                    }
                }
            }
        }
        return if (matches) 5500 else 0
    }

    private fun match(
        term: NormalizedTerm,
        query: NormalizedTerm,
        options: MatchOptions,
        alias: Boolean,
    ): Int {
        if (term.normalized == query.normalized) return if (alias) 8500 else 9000
        if (term.normalized.startsWith(query.normalized)) return 8000
        if (query.tokens.all { part -> term.tokens.any { it.startsWith(part) } }) return 7500
        if (
            options.transliteration &&
            query.transliterations.any { part ->
                term.transliterations.any { value ->
                    value.startsWith(part) ||
                        part.split(' ').all { token ->
                            value.split(' ').any { it.startsWith(token) }
                        }
                }
            }
        ) {
            return 7000
        }
        if (term.normalized.contains(query.normalized)) return 6500
        if (
            options.transliteration &&
            query.transliterations.any { part ->
                term.transliterations.any { it.contains(part) }
            }
        ) {
            return 6000
        }
        val maxDistance = when (options.fuzzy) {
            FuzzyMode.OFF -> {
                0
            }

            FuzzyMode.CONSERVATIVE -> {
                if (query.normalized.length >= 5) 1 else 0
            }

            FuzzyMode.NORMAL -> {
                if (query.normalized.length >= 7) {
                    2
                } else if (query.normalized.length >= 3) {
                    1
                } else {
                    0
                }
            }
        }
        if (maxDistance == 0) return 0
        val candidates = term.tokens.map { it to if (it == term.normalized) 0 else 150 } +
            listOf(term.normalized to 0) +
            if (options.transliteration) term.transliterations.map { it to 0 } else emptyList()
        val queries = listOf(query.normalized) +
            if (options.transliteration) query.transliterations.toList() else emptyList()
        val scores = queries.flatMap { part ->
            candidates.map { (candidate, penalty) ->
                val distance = if (
                    part.length > 128 ||
                    candidate.length > 128 ||
                    kotlin.math.abs(candidate.length - part.length) > maxDistance
                ) {
                    maxDistance + 1
                } else {
                    damerauDistance(
                        part,
                        candidate,
                    )
                }
                if (distance <= maxDistance) 5000 - distance * 100 - penalty else 0
            }
        }
        return scores.maxOrNull() ?: 0
    }

    fun damerauDistance(
        a: String,
        b: String,
    ): Int {
        val matrix = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) matrix[i][0] = i
        for (j in 0..b.length) matrix[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                matrix[i][j] = minOf(
                    matrix[i - 1][j] + 1,
                    matrix[i][j - 1] + 1,
                    matrix[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    matrix[i][j] = minOf(
                        matrix[i][j],
                        matrix[i - 2][j - 2] + 1,
                    )
                }
            }
        }
        return matrix[a.length][b.length]
    }
}
