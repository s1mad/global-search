package com.simad.global_search.core.search

data class SearchDocument(
    val id: String,
    val labels: List<NormalizedTerm>,
    val aliases: List<NormalizedTerm> = emptyList(),
    val packageTerms: List<NormalizedTerm> = emptyList(),
    internal val englishPronunciations: List<List<Set<String>>> = emptyList(),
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
                        val variants = label.tokens.map(EnglishPronunciation::variants)
                        variants.takeIf { words -> words.any { it.size > 1 } }
                    }
                } else {
                    emptyList()
                },
            )
        }
    }
}
