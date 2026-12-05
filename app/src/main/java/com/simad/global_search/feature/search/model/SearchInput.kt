package com.simad.global_search.feature.search.model

import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.search.SourceQuery

data class SearchInput(val text: String = "") {
    val parsed = SourceQuery.parse(text)

    fun changeQuery(value: String): SearchInput = start(value)

    companion object {
        fun start(value: String): SearchInput = SearchInput(text = value.take(MAX_SEARCH_QUERY_LENGTH))
    }
}
