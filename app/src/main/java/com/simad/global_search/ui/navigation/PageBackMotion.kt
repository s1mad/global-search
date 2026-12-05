package com.simad.global_search.ui.navigation

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.abs
import kotlin.math.sign

internal data class PageBackMotion(
    val scale: Float,
    val x: Float,
    val y: Float,
)

private val BackPreviewEasing = CubicBezierEasing(0f, 0f, 0f, 1f)
internal const val BACK_PREVIEW_SCALE = 0.93f

internal fun backMotion(
    progress: Float,
    width: Float,
    height: Float,
    touchDeltaY: Float,
    fromRight: Boolean,
    edgeGap: Float,
    maxTravelY: Float,
): PageBackMotion {
    val eased = BackPreviewEasing.transform(progress.coerceIn(0f, 1f))
    val scale = 1f - 0.07f * eased
    val horizontal = (width * 0.035f - edgeGap).coerceAtLeast(0f) * eased
    val vertical = (height * (1f - scale) / 2f - edgeGap).coerceIn(0f, maxTravelY)
    val y = vertical * (abs(touchDeltaY) / height.coerceAtLeast(1f)).coerceIn(0f, 1f) *
        sign(touchDeltaY)
    return PageBackMotion(scale = scale, x = if (fromRight) -horizontal else horizontal, y = y)
}

internal fun exitBackMotion(
    motion: PageBackMotion,
    progress: Float,
    width: Float,
): PageBackMotion {
    val exit = progress.coerceIn(0f, 1f)
    val outside = width * (1f + (1f - motion.scale) / 2f)
    return motion.copy(
        x = motion.x + (outside - motion.x) * exit,
        y = motion.y * (1f - exit),
    )
}
