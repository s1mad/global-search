package com.simad.global_search

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.simad.global_search.ui.theme.calendarBadgeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarBadgeColorsTest {
    @Test
    fun calendarTintsTheBadgeAndKeepsReadableDatesInBothThemes() {
        val calendarColors = listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue, Color(0xff777777))
        for (scheme in listOf(lightColorScheme(), darkColorScheme())) {
            val appBadge = scheme.calendarBadgeColors(null)
            assertEquals(scheme.primaryContainer, appBadge.background)
            assertEquals(scheme.onPrimaryContainer, appBadge.foreground)
            val badges = calendarColors.map(scheme::calendarBadgeColors)
            assertNotEquals(badges.first().background, badges.last().background)
            assertNotEquals(badges.first().foreground, badges.last().foreground)
            for (badge in badges) {
                val text = badge.foreground.luminance()
                val background = badge.background.luminance()
                val contrast = (maxOf(text, background) + 0.05f) / (minOf(text, background) + 0.05f)
                assertTrue("Contrast is $contrast for $badge", contrast >= 4.5f)
            }
        }
    }
}
