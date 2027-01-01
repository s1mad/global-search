package com.simad.global_search.core.search

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchDocument
import kotlin.math.abs

object SearchRanker {
    private const val PRONUNCIATION_SCORE = 5500
    private const val FUZZY_PRONUNCIATION_SCORE = 4600

    fun score(
        document: SearchDocument,
        query: NormalizedTerm,
        options: MatchOptions = MatchOptions(),
    ): Int {
        if (query.normalized.isBlank()) return 0
        val directScore = maxOf(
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
        )
        if (directScore >= PRONUNCIATION_SCORE) return directScore
        return maxOf(directScore, pronunciationScore(document, query, options))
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
        val budget = fuzzyDistanceLimit(query.normalized.length, options.fuzzy)
        var bestDistance = budget + 1
        for (variant in query.transliterations) {
            val words = variant.split(' ')
            if (words.size != query.tokens.size) continue
            for (label in document.englishPronunciations) {
                val distance = pronunciationDistance(label, words, query.tokens, options.fuzzy, budget)
                if (distance == 0) return PRONUNCIATION_SCORE
                bestDistance = minOf(bestDistance, distance)
            }
        }
        return if (bestDistance <= budget) FUZZY_PRONUNCIATION_SCORE - bestDistance * 100 else 0
    }

    private fun pronunciationDistance(
        label: List<Set<String>>,
        words: List<String>,
        tokens: List<String>,
        fuzzy: FuzzyMode,
        budget: Int,
    ): Int {
        var remaining = budget
        for (index in words.indices) {
            val word = words[index]
            val length = minOf(word.length, tokens[index].length)
            val limit = if (length >= 4) minOf(remaining, fuzzyDistanceLimit(length, fuzzy)) else 0
            val distance = pronunciationWordDistance(label, word, limit, allowFuzzyPrefix = length >= 5)
            if (distance > limit) return budget + 1
            remaining -= distance
        }
        return budget - remaining
    }

    private fun pronunciationWordDistance(
        label: List<Set<String>>,
        word: String,
        limit: Int,
        allowFuzzyPrefix: Boolean,
    ): Int {
        if (label.any { spellings -> word in spellings || (word.length >= 4 && spellings.any { it.startsWith(word) }) }) return 0
        if (limit == 0) return 1
        var bestDistance = limit + 1
        for (spellings in label) {
            for (spelling in spellings) {
                bestDistance = minOf(bestDistance, limitedDistance(word, spelling, limit))
                if (bestDistance == 1 || (allowFuzzyPrefix && fuzzyPrefixMatches(word, spelling))) return 1
            }
        }
        return bestDistance
    }

    private fun fuzzyPrefixMatches(
        word: String,
        spelling: String,
    ): Boolean = (word.length - 1..minOf(word.length + 1, spelling.lastIndex)).any { length ->
        limitedDistance(word, spelling.take(length), 1) == 1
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
        val maxDistance = fuzzyDistanceLimit(query.normalized.length, options.fuzzy)
        if (maxDistance == 0) return 0
        val candidates = term.tokens.map { it to if (it == term.normalized) 0 else 150 } +
            listOf(term.normalized to 0) +
            if (options.transliteration) term.transliterations.map { it to 0 } else emptyList()
        val queries = listOf(query.normalized) +
            if (options.transliteration) query.transliterations.toList() else emptyList()
        val scores = queries.flatMap { part ->
            candidates.map { (candidate, penalty) ->
                val distance = limitedDistance(part, candidate, maxDistance)
                if (distance <= maxDistance) 5000 - distance * 100 - penalty else 0
            }
        }
        return scores.maxOrNull() ?: 0
    }

    private fun fuzzyDistanceLimit(
        length: Int,
        fuzzy: FuzzyMode,
    ): Int = when (fuzzy) {
        FuzzyMode.OFF -> 0

        FuzzyMode.CONSERVATIVE -> if (length >= 5) 1 else 0

        FuzzyMode.NORMAL -> when {
            length >= 7 -> 2
            length >= 3 -> 1
            else -> 0
        }
    }

    private fun limitedDistance(
        a: String,
        b: String,
        limit: Int,
    ): Int = if (a.length > 128 || b.length > 128 || abs(a.length - b.length) > limit) {
        limit + 1
    } else {
        damerauDistance(a, b)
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
