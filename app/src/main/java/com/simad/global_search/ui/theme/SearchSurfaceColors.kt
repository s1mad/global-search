package com.simad.global_search.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal fun ColorScheme.searchResultColor(selected: Boolean = false): Color {
    if (!selected) return surfaceContainerLow
    return toneAgainst(
        tint = primaryContainer,
        background = surfaceContainerLow,
        fallback = onSurface,
        minimumContrast = 1.25f,
    )
}

internal fun toneAgainst(
    tint: Color,
    background: Color,
    fallback: Color,
    minimumContrast: Float = 4.5f,
): Color {
    val backgroundLuminance = background.luminance()
    for (step in 0..20) {
        val candidate = lerp(tint, fallback, step / 20f)
        val luminance = candidate.luminance()
        val contrast = (maxOf(luminance, backgroundLuminance) + 0.05f) / (minOf(luminance, backgroundLuminance) + 0.05f)
        if (contrast >= minimumContrast) return candidate
    }
    return fallback
}

internal data class CalendarBadgeColors(
    val background: Color,
    val foreground: Color,
)

private fun contrastingTone(background: Color) = if (background.luminance() >= 0.179f) Color.Black else Color.White

internal fun ColorScheme.calendarBadgeColors(
    calendarColor: Color?,
    card: Color,
): CalendarBadgeColors {
    val tint = calendarColor?.let { lerp(surfaceContainerHigh, it, 0.32f) } ?: primaryContainer
    val background = toneAgainst(tint, card, contrastingTone(card), minimumContrast = 1.5f)
    val foreground = toneAgainst(calendarColor ?: onPrimaryContainer, background, contrastingTone(background))
    return CalendarBadgeColors(background, foreground)
}
