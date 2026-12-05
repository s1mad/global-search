package com.simad.global_search.feature.search.model

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.index.IndexIssue

data class SearchState(
    val query: String = "",
    val sourceFilter: SearchSource? = null,
    val providers: Map<SearchSource, SearchProviderSnapshot> = emptyMap(),
) {
    val sections: Map<SearchSource, List<SearchResult>> by lazy {
        buildMap {
            providers.forEach { (source, snapshot) -> snapshot.displayed?.let { put(source, it) } }
        }
    }

    val pendingSources: Set<SearchSource>
        get() = providers.filterValues { it.phase == SearchProviderPhase.Pending }.keys

    val errors: Set<SearchSource>
        get() = providers.filterValues { it.phase == SearchProviderPhase.Failed }.keys

    val isSearching: Boolean
        get() = providers.values.any { it.phase == SearchProviderPhase.Pending } && providers.values.none { !it.displayed.isNullOrEmpty() }
}

data class SearchResultOrigin(
    val query: String,
    val sourceFilter: SearchSource?,
)

enum class SearchProviderPhase { Pending, Ready, Failed }

data class SearchProviderSnapshot(
    val phase: SearchProviderPhase,
    val displayed: List<SearchResult>? = null,
    val analysis: SearchAnalysis? = null,
    val indexGeneration: Long? = null,
    val indexIssue: IndexIssue? = null,
    val origin: SearchResultOrigin? = null,
)

internal fun SearchSource?.includesSearchSource(source: SearchSource): Boolean = this == null || this == source || (this == SearchSource.CALCULATOR && source == SearchSource.CONVERTER)
