package com.simad.global_search.feature.search.ui.animations

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

private const val RESULT_PRIORITY_RANGE = 4f
internal val SearchFadeIn = tween<Float>(durationMillis = 105)
internal val SearchFadeOut = tween<Float>(durationMillis = 85)
private val SearchAppEdgeFadeOut = tween<Float>(durationMillis = 160, easing = LinearEasing)

internal fun searchFadeOut(appEdge: Boolean) = if (appEdge) SearchAppEdgeFadeOut else SearchFadeOut

internal enum class SearchMotionLayer(val base: Float) {
    APP_TILE(-2f),
    APPS_HEADER(-1f),
    RESULT(0f),
}

@Composable
internal fun Modifier.searchResultMotion(
    scope: LazyGridItemScope,
    generation: Int,
    enabled: Boolean,
    priority: Float,
    motionLayer: SearchMotionLayer,
    resumesExit: Boolean,
    appEdge: Boolean,
    fadeOut: Boolean,
): Modifier {
    val arrived = remember { generation }
    if (!enabled) return this
    val order = (generation - arrived) + priority / RESULT_PRIORITY_RANGE
    val orderWithinLayer = order / (order + 1f)
    return with(scope) {
        this@searchResultMotion.animateItem(
            fadeInSpec = if (resumesExit) SearchFadeIn else snap(),
            fadeOutSpec = if (fadeOut) searchFadeOut(appEdge) else null,
            placementSpec = null,
        )
    }.zIndex(motionLayer.base + orderWithinLayer)
}
