package com.simad.global_search.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.simad.global_search.core.settings.AnimationType

@Composable
internal fun animateColorScheme(target: ColorScheme): ColorScheme {
    if (!animationsEnabled(AnimationType.APPEARANCE)) return target
    var start by remember { mutableStateOf(target) }
    var destination by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val displayed = blendScheme(from = start, to = destination, progress = progress.value)
    LaunchedEffect(target) {
        if (destination != target) {
            start = displayed
            destination = target
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240),
            )
        }
    }
    return displayed
}

private fun blendScheme(
    from: ColorScheme,
    to: ColorScheme,
    progress: Float,
): ColorScheme {
    fun mix(color: ColorScheme.() -> Color) = lerp(start = from.color(), stop = to.color(), fraction = progress)

    return to.copy(
        primary = mix { primary },
        onPrimary = mix { onPrimary },
        primaryContainer = mix { primaryContainer },
        onPrimaryContainer = mix { onPrimaryContainer },
        secondary = mix { secondary },
        onSecondary = mix { onSecondary },
        secondaryContainer = mix { secondaryContainer },
        onSecondaryContainer = mix { onSecondaryContainer },
        tertiary = mix { tertiary },
        onTertiary = mix { onTertiary },
        tertiaryContainer = mix { tertiaryContainer },
        onTertiaryContainer = mix { onTertiaryContainer },
        background = mix { background },
        onBackground = mix { onBackground },
        surface = mix { surface },
        onSurface = mix { onSurface },
        surfaceVariant = mix { surfaceVariant },
        onSurfaceVariant = mix { onSurfaceVariant },
        surfaceTint = mix { surfaceTint },
        inverseSurface = mix { inverseSurface },
        inverseOnSurface = mix { inverseOnSurface },
        inversePrimary = mix { inversePrimary },
        error = mix { error },
        onError = mix { onError },
        errorContainer = mix { errorContainer },
        onErrorContainer = mix { onErrorContainer },
        outline = mix { outline },
        outlineVariant = mix { outlineVariant },
        scrim = mix { scrim },
        surfaceDim = mix { surfaceDim },
        surfaceBright = mix { surfaceBright },
        surfaceContainerLowest = mix { surfaceContainerLowest },
        surfaceContainerLow = mix { surfaceContainerLow },
        surfaceContainer = mix { surfaceContainer },
        surfaceContainerHigh = mix { surfaceContainerHigh },
        surfaceContainerHighest = mix { surfaceContainerHighest },
    )
}
