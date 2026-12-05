package com.simad.global_search.core.search

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class FuzzyMode(
    @StringRes val title: Int,
) {
    OFF(R.string.fuzzy_off),
    CONSERVATIVE(R.string.fuzzy_conservative),
    NORMAL(R.string.fuzzy_normal),
}
