package com.simad.global_search

import androidx.compose.ui.graphics.luminance
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.ui.theme.fixedPalette
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnActionColorTest {
    @Test
    fun columnActionsRemainReadableOnEveryFixedSurface() {
        for (dark in listOf(false, true)) {
            for (palette in ThemePalette.entries) {
                val scheme = fixedPalette(palette, dark)
                val colors = listOf(scheme.onPrimary to scheme.primary, scheme.onSecondaryContainer to scheme.secondaryContainer)
                for ((foreground, surface) in colors) {
                    val label = foreground.luminance()
                    val background = surface.luminance()
                    val ratio = (maxOf(label, background) + 0.05f) / (minOf(label, background) + 0.05f)
                    assertTrue("$palette dark=$dark contrast=$ratio", ratio >= 4.5f)
                }
            }
        }
    }
}
