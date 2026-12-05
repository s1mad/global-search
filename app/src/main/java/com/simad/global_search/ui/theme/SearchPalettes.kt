package com.simad.global_search.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.simad.global_search.core.settings.ThemePalette

internal fun searchPalette(
    context: Context,
    palette: ThemePalette,
    dark: Boolean,
): ColorScheme {
    if (palette == ThemePalette.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    return fixedPalette(palette = palette, dark = dark)
}

internal fun paletteHue(palette: ThemePalette): Float = when (palette) {
    ThemePalette.SYSTEM,
    ThemePalette.PURPLE,
    -> 270f

    ThemePalette.BLUE -> 215f

    ThemePalette.GREEN -> 155f

    ThemePalette.ROSE -> 345f

    ThemePalette.ORANGE -> 30f
}

internal fun fixedPalette(
    palette: ThemePalette,
    dark: Boolean,
): ColorScheme {
    val hue = paletteHue(palette)

    fun tone(
        lightness: Float,
        saturation: Float = .12f,
        shift: Float = 0f,
    ) = Color.hsl(
        hue = (hue + shift) % 360f,
        saturation = saturation,
        lightness = lightness,
    )
    val primary = tone(
        lightness = if (dark) .80f else .34f,
        saturation = .48f,
    )
    val onPrimary = if (dark) {
        tone(lightness = .16f, saturation = .48f)
    } else {
        Color.White
    }
    val container = tone(
        lightness = if (dark) .25f else .91f,
        saturation = .40f,
    )
    val onContainer = tone(
        lightness = if (dark) .91f else .13f,
        saturation = .35f,
    )
    val background = tone(lightness = if (dark) .065f else .985f)
    val foreground = tone(lightness = if (dark) .91f else .10f)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = tone(
            lightness = if (dark) .78f else .34f,
            saturation = .18f,
        ),
        onSecondary = onPrimary,
        secondaryContainer = tone(
            lightness = if (dark) .25f else .91f,
            saturation = .18f,
        ),
        onSecondaryContainer = onContainer,
        tertiary = tone(
            lightness = if (dark) .80f else .34f,
            saturation = .35f,
            shift = 60f,
        ),
        onTertiary = onPrimary,
        tertiaryContainer = tone(
            lightness = if (dark) .25f else .91f,
            saturation = .30f,
            shift = 60f,
        ),
        onTertiaryContainer = onContainer,
        background = background,
        onBackground = foreground,
        surface = background,
        onSurface = foreground,
        surfaceVariant = tone(if (dark) .27f else .90f),
        onSurfaceVariant = tone(if (dark) .80f else .30f),
        surfaceTint = primary,
        outline = tone(if (dark) .60f else .48f),
        outlineVariant = tone(if (dark) .28f else .79f),
        surfaceDim = tone(if (dark) .065f else .87f),
        surfaceBright = tone(if (dark) .24f else .985f),
        surfaceContainerLowest = tone(if (dark) .04f else 1f),
        surfaceContainerLow = tone(if (dark) .10f else .965f),
        surfaceContainer = tone(if (dark) .13f else .94f),
        surfaceContainerHigh = tone(if (dark) .17f else .915f),
        surfaceContainerHighest = tone(if (dark) .21f else .89f),
        inverseSurface = tone(if (dark) .91f else .20f),
        inverseOnSurface = tone(if (dark) .20f else .96f),
        inversePrimary = tone(
            lightness = if (dark) .34f else .80f,
            saturation = .48f,
        ),
    )
}
