package com.simad.global_search.feature.search.ui.animations

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.util.lerp
import com.simad.global_search.ui.theme.AppMotion

private val PullFilledFrame = SettingsPulseFrame(scale = 1f, amplitude = 0f)

internal suspend fun animateSettingsPulse(
    start: SettingsPulseFrame,
    completed: Boolean,
    onFrame: (SettingsPulseFrame) -> Unit,
) {
    val target = if (completed) PullFilledFrame else PullRestFrame
    if (completed || start != target) {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = if (completed) {
                tween(durationMillis = AppMotion.SPATIAL_DURATION, easing = LinearEasing)
            } else {
                tween(
                    durationMillis = AppMotion.SPATIAL_DURATION / 2,
                    easing = AppMotion.spatialEasing,
                )
            },
        ) { fraction, _ ->
            onFrame(
                if (completed) {
                    val animated = settingsPulseFrame(phase = fraction)
                    SettingsPulseFrame(
                        scale = animated.scale + (start.scale - 1f) * (1f - fraction),
                        amplitude = start.amplitude * animated.amplitude,
                    )
                } else {
                    SettingsPulseFrame(
                        scale = lerp(start.scale, target.scale, fraction),
                        amplitude = lerp(start.amplitude, target.amplitude, fraction),
                    )
                },
            )
        }
    }
    onFrame(target)
}

@Composable
internal fun settingsRevealDistance(distance: Float): State<Float> = animateFloatAsState(
    targetValue = distance,
    animationSpec = if (distance > 0f) snap() else AppMotion.spatial(),
    label = "Settings pull",
)

internal val PullRestFrame = SettingsPulseFrame(scale = 1f, amplitude = 1f)

internal data class SettingsPulseFrame(
    val scale: Float,
    val amplitude: Float,
)

internal fun settingsPulseFrame(phase: Float): SettingsPulseFrame {
    val peak = 0.27f
    val lift = if (phase < peak) {
        AppMotion.spatialEasing.transform(phase / peak)
    } else {
        1f - AppMotion.spatialEasing.transform((phase - peak) / (1f - peak))
    }
    return SettingsPulseFrame(
        scale = 1f + 0.24f * lift,
        amplitude = 1f - AppMotion.spatialEasing.transform(phase),
    )
}
