package com.simad.global_search.feature.search.providers.contacts

import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchRanker

internal class ContactNameSearch(
    queries: List<NormalizedTerm>,
    private val options: MatchOptions,
) {
    private val alternatives = queries.flatMapIndexed { index, query ->
        val penalty = index * 30
        val labels = relatedNames.firstOrNull { query.normalized in it }.orEmpty()
        listOf(query to penalty) + labels
            .filterNot { it == query.normalized }
            .map { SearchNormalizer.normalize(it) to (penalty + 350) }
    }

    fun score(document: SearchDocument): Int = alternatives
        .maxOfOrNull { (term, penalty) ->
            SearchRanker.score(document = document, query = term, options = options) - penalty
        }?.coerceAtLeast(0) ?: 0

    private companion object {
        val relatedNames = listOf(
            setOf("мама", "маму", "маме", "мамочка", "mom", "mum", "mommy", "mother"),
            setOf("папа", "папу", "папе", "папочка", "dad", "daddy", "father"),
            setOf("бабушка", "бабушку", "бабушке", "grandma", "grandmother"),
            setOf("дедушка", "дедушку", "дедушке", "grandpa", "grandfather"),
            setOf("сестра", "сестре", "сестру", "sister"),
            setOf("брат", "брату", "brother"),
        )
    }
}
