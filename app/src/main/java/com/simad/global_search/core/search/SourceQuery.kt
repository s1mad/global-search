package com.simad.global_search.core.search

import com.simad.global_search.core.search.SearchSource
import java.util.Locale

object SourceQuery {
    data class Parsed(
        val query: String,
        val source: SearchSource?,
    )

    fun parse(query: String): Parsed {
        val colon = query.indexOf(':')
        if (colon !in 1..16) return Parsed(query = query, source = null)
        val prefix = query.take(colon).trim().lowercase(Locale.ROOT)
        val source = SearchSource.entries.firstOrNull { prefix in it.queryPrefixes }
            ?: return Parsed(query = query, source = null)
        return Parsed(query = query.substring(colon + 1).trimStart(), source = source)
    }
}

internal const val MAX_SEARCH_QUERY_LENGTH = 512
