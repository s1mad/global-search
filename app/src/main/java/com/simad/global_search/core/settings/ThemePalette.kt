package com.simad.global_search.core.settings

import android.os.Build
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
    ;

    internal fun effective(sdk: Int = Build.VERSION.SDK_INT): ThemePalette = if (this == SYSTEM && sdk < Build.VERSION_CODES.S) BLUE else this

    companion object {
        internal fun available(sdk: Int = Build.VERSION.SDK_INT): List<ThemePalette> = entries.filter { it.effective(sdk) == it }
    }
}
