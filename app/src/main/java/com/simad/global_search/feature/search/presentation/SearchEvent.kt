package com.simad.global_search.feature.search.presentation

import com.simad.global_search.feature.search.model.SearchResult

sealed interface SearchEvent {
    data class QueryChanged(val query: String) : SearchEvent

    data class ResultOpened(
        val result: SearchResult,
        val message: SearchMessage? = null,
        val query: String? = null,
    ) : SearchEvent

    data class MessageShown(val message: SearchMessage) : SearchEvent

    data object RefreshFiles : SearchEvent
}
