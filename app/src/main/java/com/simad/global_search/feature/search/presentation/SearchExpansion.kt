package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ResultExpansion

@ConsistentCopyVisibility
internal data class SearchExpansion private constructor(
    private val source: SearchSource?,
    private val sections: Map<SearchSource, ExpandedSection> = emptyMap(),
) {
    val counts: Map<SearchSource, Int> get() = sections.mapValues { it.value.count }

    fun withCurrentResults(state: SearchUiState): SearchExpansion = if (source != state.results.sourceFilter) {
        empty(state)
    } else {
        copy(sections = sections.filter { (source, section) -> section.query == state.displayedQuery(source) })
    }

    fun expand(
        state: SearchUiState,
        source: SearchSource,
        batch: Int,
    ): SearchExpansion = copy(
        sections = sections + (source to ExpandedSection(state.displayedQuery(source), (sections[source]?.count ?: 0) + batch)),
    )

    fun collapse(source: SearchSource): SearchExpansion = copy(sections = sections - source)

    fun save(): ArrayList<String> = ArrayList(
        listOf("", "", source?.name.orEmpty()) + sections.flatMap { (source, section) ->
            listOf(source.name, "${section.count}:${section.query}")
        },
    )

    private data class ExpandedSection(
        val query: String,
        val count: Int,
    )

    companion object {
        fun empty(state: SearchUiState) = SearchExpansion(source = state.results.sourceFilter)

        fun restore(saved: List<String>): SearchExpansion? {
            if (saved.size < 3) return null
            return SearchExpansion(
                source = SearchSource.entries.firstOrNull { it.name == saved[2] },
                sections = saved
                    .drop(3)
                    .chunked(2)
                    .mapNotNull { entry ->
                        val source = SearchSource.entries.firstOrNull { it.name == entry[0] } ?: return@mapNotNull null
                        val value = entry.getOrNull(1) ?: return@mapNotNull null
                        val count = value.substringBefore(':').toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                        val query = value.substringAfter(':', missingDelimiterValue = saved[if (source == SearchSource.CALENDAR) 1 else 0])
                        source to ExpandedSection(query, count)
                    }.toMap(),
            )
        }
    }
}

private fun SearchUiState.displayedQuery(source: SearchSource): String = sources[source]?.origin?.query ?: results.query

internal fun SearchUiState.expandSection(source: SearchSource): SearchExpansion? {
    val action = sections.sections.firstOrNull { it.source == source }?.action as? SearchSectionAction.More ?: return null
    if (!action.enabled) return null
    val batch = ResultExpansion.batch(rows = preferences.expandedResultLimit, columns = preferences.resultColumns.forSource(source))
    return (expansion ?: SearchExpansion.empty(this)).expand(this, source, batch)
}

internal fun SearchUiState.collapseSection(source: SearchSource): SearchExpansion? {
    if (!hasCurrentResults(source)) return null
    val section = sections.sections.firstOrNull { it.source == source } ?: return null
    val allowed = when (section.action) {
        is SearchSectionAction.More -> section.action.enabled && section.action.canCollapse
        is SearchSectionAction.Collapse -> section.action.enabled
        else -> false
    }
    if (!allowed && !section.collapseAtEnd) return null
    return expansion?.collapse(source)
}
