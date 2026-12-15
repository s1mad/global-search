package com.simad.global_search.feature.settings.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntSize
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.delay

@Composable
internal fun rememberSettingsHighlight(
    targetKey: String?,
    active: Boolean,
): State<Float>? {
    if (targetKey == null || !animationsEnabled(AnimationType.APPEARANCE)) return null

    val highlight = remember(targetKey) { Animatable(0f) }
    var played by rememberSaveable(targetKey) { mutableStateOf(false) }
    LaunchedEffect(targetKey, active) {
        if (!active) {
            highlight.snapTo(0f)
        } else if (!played) {
            delay(AppMotion.SPATIAL_DURATION.toLong())
            played = true
            repeat(3) {
                highlight.animateTo(0.16f, tween(durationMillis = 240))
                highlight.animateTo(0f, tween(durationMillis = 360))
                delay(120)
            }
        }
    }
    return highlight.asState()
}

internal class SettingsArrival(
    val id: String,
    val highlight: State<Float>?,
) {
    val requester = BringIntoViewRequester()
    var targetSize by mutableStateOf<IntSize?>(null)
}

internal val LocalSettingsArrival = staticCompositionLocalOf<SettingsArrival?> { null }

@Composable
internal fun settingsTargetHighlight(id: String): State<Float>? = LocalSettingsArrival.current?.takeIf { it.id == id }?.highlight

@Composable
internal fun Modifier.settingsTarget(
    id: String,
    shape: Shape? = null,
): Modifier {
    val arrival = LocalSettingsArrival.current?.takeIf { it.id == id } ?: return this
    val anchored = bringIntoViewRequester(arrival.requester).onPlaced { arrival.targetSize = it.size }
    if (shape == null) return anchored
    val color = MaterialTheme.colorScheme.primary
    return anchored.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawWithContent {
            drawContent()
            val alpha = arrival.highlight?.value ?: 0f
            if (alpha > 0f) drawOutline(outline, color.copy(alpha = alpha))
        }
    }
}
