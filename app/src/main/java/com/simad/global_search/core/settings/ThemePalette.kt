package com.simad.global_search.core.settings

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class ThemePalette(
    @get:StringRes val title: Int,
) {
    SYSTEM(R.string.wallpaper),
    PURPLE(R.string.purple),
    BLUE(R.string.blue),
    GREEN(R.string.green),
    ROSE(R.string.rose),
    ORANGE(R.string.orange),
}
