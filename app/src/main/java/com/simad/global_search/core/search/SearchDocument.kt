package com.simad.global_search.core.search

data class SearchDocument(
    val id: String,
    val labels: List<NormalizedTerm>,
    val aliases: List<NormalizedTerm> = emptyList(),
    val packageTerms: List<NormalizedTerm> = emptyList(),
    internal val englishPronunciations: List<Set<String>> = emptyList(),
) {
    companion object {
        fun create(
            id: String,
            labels: List<String>,
            aliases: List<String> = emptyList(),
            packageName: String = "",
            includeEnglishPronunciation: Boolean = false,
        ): SearchDocument {
            val normalizedLabels = labels.distinct().map(SearchNormalizer::normalize)
            return SearchDocument(
                id = id,
                labels = normalizedLabels,
                aliases = aliases.distinct().map(SearchNormalizer::normalize),
                packageTerms = if (packageName.isBlank()) {
                    emptyList()
                } else {
                    listOf(SearchNormalizer.normalize(packageName))
                },
                englishPronunciations = if (includeEnglishPronunciation) {
                    normalizedLabels.mapNotNull { label ->
                        val words = label.tokens.map { word ->
                            if (word.all { it in 'a'..'z' }) word.replace("ea", "i") else word
                        }
                        words.takeUnless { it == label.tokens }?.toSet()
                    }
                } else {
                    emptyList()
                },
            )
        }
    }
}
