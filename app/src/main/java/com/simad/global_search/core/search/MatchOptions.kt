package com.simad.global_search.core.search

import com.simad.global_search.core.search.FuzzyMode

data class MatchOptions(
    val transliteration: Boolean = true,
    val fuzzy: FuzzyMode = FuzzyMode.NORMAL,
)
