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

internal fun ColorScheme.calendarBadgeColors(calendarColor: Color?): CalendarBadgeColors {
    if (calendarColor == null) return CalendarBadgeColors(primaryContainer, onPrimaryContainer)
    val background = lerp(surfaceContainerHigh, calendarColor, 0.28f)
    val fallback = if (background.luminance() >= 0.175f) Color.Black else Color.White
    val foreground = toneAgainst(tint = calendarColor, background = background, fallback = fallback)
    return CalendarBadgeColors(background, foreground)
}
