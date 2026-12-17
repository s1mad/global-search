package com.simad.global_search

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.simad.global_search.feature.search.presentation.EventAccent
import com.simad.global_search.feature.search.ui.elements.calendarCardColor
import com.simad.global_search.ui.theme.calendarBadgeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarBadgeColorsTest {
    @Test
    fun calendarTintsTheBadgeAndKeepsReadableDatesInBothThemes() {
        val calendarColors = listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue, Color(0xff777777))
        for (scheme in listOf(lightColorScheme(), darkColorScheme())) {
            val cards = EventAccent.entries.map { scheme.calendarCardColor(it, false) }
            assertEquals(4, cards.distinct().size)
            for (card in cards + scheme.calendarCardColor(EventAccent.DEFAULT, true)) {
                for (color in calendarColors + listOf(card, null)) {
                    val badge = scheme.calendarBadgeColors(color, card)
                    assertTrue(contrast(badge.background, card) >= 1.5f)
                    assertTrue(contrast(badge.foreground, badge.background) >= 4.5f)
                }
            }
        }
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
