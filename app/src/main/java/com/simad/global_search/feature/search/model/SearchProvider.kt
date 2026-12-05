package com.simad.global_search.feature.search.model

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.index.IndexIssue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SearchProvider {
    val source: SearchSource

    fun search(request: SearchRequest): Flow<List<SearchResult>>

    fun updates(request: SearchRequest): Flow<SearchProviderUpdate> = search(request).map { SearchProviderUpdate(results = it) }
}

data class SearchProviderUpdate(
    val results: List<SearchResult>,
    val analysis: SearchAnalysis? = null,
    val indexGeneration: Long? = null,
    val indexIssue: IndexIssue? = null,
)

sealed interface SearchAnalysis {
    data class Calculator(
        val recognized: Boolean,
        val problem: CalculationProblem?,
    ) : SearchAnalysis

    data class Converter(
        val explicitCurrency: Boolean,
        val unit: Boolean,
    ) : SearchAnalysis
}

data class SearchRequest(
    val query: String,
    val term: NormalizedTerm,
    val options: MatchOptions,
    val sourceFilter: SearchSource? = null,
    val showSettingsOnHome: Boolean = false,
)
