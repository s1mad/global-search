package com.simad.global_search.core.settings

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class Appearance(
    @get:StringRes val title: Int,
) {
    SYSTEM(R.string.system),
    LIGHT(R.string.light),
    DARK(R.string.dark),
}
