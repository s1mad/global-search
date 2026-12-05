package com.simad.global_search.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.simad.global_search.ui.theme.AppMotion

internal const val APP_ARRIVAL_DELAY = 32
private val AppFadeIn = tween<Float>(durationMillis = 110, delayMillis = APP_ARRIVAL_DELAY)
private val AppFadeOut = tween<Float>(durationMillis = 64)

internal fun Modifier.appTileMotion(
    scope: LazyGridItemScope,
    placementSpec: FiniteAnimationSpec<IntOffset>? = AppMotion.spatial(),
): Modifier = with(scope) {
    this@appTileMotion.animateItem(
        fadeInSpec = AppFadeIn,
        fadeOutSpec = AppFadeOut,
        placementSpec = placementSpec,
    )
}
