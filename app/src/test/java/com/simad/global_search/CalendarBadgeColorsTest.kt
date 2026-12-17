package com.simad.global_search

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.feature.search.presentation.EventAccent
import com.simad.global_search.feature.search.ui.elements.calendarCardColor
import com.simad.global_search.ui.theme.calendarBadgeColors
import com.simad.global_search.ui.theme.fixedPalette
import com.simad.global_search.ui.theme.toneAgainst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarBadgeColorsTest {
    @Test
    fun eventStatesUseDistinctStepsOfTheSameSurfacePalette() {
        val accents = listOf(EventAccent.DEFAULT, EventAccent.FINISHED, EventAccent.UPCOMING, EventAccent.ONGOING)
        for (dark in listOf(false, true)) {
            for (scheme in schemes(dark)) {
                val cards = accents.map { scheme.calendarCardColor(it) }
                assertEquals(
                    listOf(scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest),
                    cards,
                )
                for ((lessEmphasis, moreEmphasis) in cards.zipWithNext()) {
                    val separation = contrast(lessEmphasis, moreEmphasis)
                    assertTrue("Adjacent calendar tones had contrast $separation with dark=$dark", separation in 1.04f..1.25f)
                    assertEquals(dark, moreEmphasis.luminance() > lessEmphasis.luminance())
                }
                for ((accent, card) in accents.zip(cards)) {
                    val title = if (accent == EventAccent.ONGOING) scheme.onPrimaryContainer else scheme.onSurface
                    val details = if (accent == EventAccent.DEFAULT) scheme.onSurfaceVariant else toneAgainst(scheme.primary, card, title)
                    assertTrue(contrast(title, card) >= 4.5f)
                    assertTrue(contrast(details, card) >= 4.5f)
                    assertTrue(contrast(scheme.onSurfaceVariant, card) >= 4.5f)
                    assertTrue(contrast(scheme.primary, card) >= 3f)
                }
            }
        }
    }

    @Test
    fun calendarTintsTheBadgeAndKeepsReadableDatesInBothThemes() {
        val calendarColors = listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue, Color(0xff777777))
        for (scheme in schemes(dark = false) + schemes(dark = true)) {
            val cards = EventAccent.entries.map { scheme.calendarCardColor(it) }
            for (card in cards) {
                for (color in calendarColors + listOf(card, null)) {
                    val badge = scheme.calendarBadgeColors(color, card)
                    assertTrue(contrast(badge.background, card) >= 1.5f)
                    assertTrue(contrast(badge.foreground, badge.background) >= 4.5f)
                }
            }
        }
    }

    private fun schemes(dark: Boolean): List<ColorScheme> {
        val default = if (dark) darkColorScheme() else lightColorScheme()
        return ThemePalette.entries.map { fixedPalette(palette = it, dark = dark) } + default
    }

    private fun contrast(
        first: Color,
        second: Color,
    ): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }
}
