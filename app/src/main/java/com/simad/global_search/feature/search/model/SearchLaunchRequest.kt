package com.simad.global_search.feature.search.model

internal data class SearchLaunchRequest(
    val id: Int,
    val query: String,
    val selectQuery: Boolean,
)
