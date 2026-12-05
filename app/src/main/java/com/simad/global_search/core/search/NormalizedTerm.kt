package com.simad.global_search.core.search

data class NormalizedTerm(
    val original: String,
    val normalized: String,
    val transliterations: Set<String>,
    val tokens: List<String>,
)
