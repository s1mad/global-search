package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp

private const val FULL_UNMATCHED_FADE_OVERLAP = 0.35f
private const val VISIBILITY_INTERVALS = 12

internal class GlyphVisibility private constructor(
    private val firstOverlap: Float,
    private val lastOverlap: Float,
    private val visibility: FloatArray,
) {
    fun at(motion: Float): Float {
        val index = ((motion - firstOverlap) / (lastOverlap - firstOverlap)).coerceIn(0f, 1f) * visibility.lastIndex
        val lower = index.toInt()
        val upper = (lower + 1).coerceAtMost(visibility.lastIndex)
        return lerp(visibility[lower], visibility[upper], index - lower)
    }

    companion object {
        fun duringResize(
            bounds: Rect,
            startInk: Rect,
            endInk: Rect,
            fadesOut: Boolean,
        ): GlyphVisibility? {
            var first = 0f
            var last = 1f

            fun overlaps(
                start: Float,
                end: Float,
            ): Boolean {
                if (start <= 0f && end <= 0f) return false
                if (start <= 0f) first = maxOf(first, -start / (end - start))
                if (end <= 0f) last = minOf(last, start / (start - end))
                return first < last
            }

            if (!overlaps(bounds.right - startInk.left, bounds.right - endInk.left) ||
                !overlaps(startInk.right - bounds.left, endInk.right - bounds.left) ||
                !overlaps(bounds.bottom - startInk.top, bounds.bottom - endInk.top) ||
                !overlaps(startInk.bottom - bounds.top, endInk.bottom - bounds.top)
            ) {
                return null
            }

            val visibility = FloatArray(VISIBILITY_INTERVALS + 1) { index ->
                val motion = lerp(first, last, index.toFloat() / VISIBILITY_INTERVALS)
                visibilityAtOverlap(bounds, lerp(startInk, endInk, motion))
            }
            if (fadesOut) {
                for (index in 1..visibility.lastIndex) {
                    visibility[index] = minOf(visibility[index - 1], visibility[index])
                }
            } else {
                for (index in visibility.lastIndex - 1 downTo 0) {
                    visibility[index] = minOf(visibility[index + 1], visibility[index])
                }
            }
            return GlyphVisibility(first, last, visibility)
        }
    }
}

private fun visibilityAtOverlap(
    bounds: Rect,
    ink: Rect,
): Float {
    if (!bounds.overlaps(ink)) return 1f
    val overlap = bounds.intersect(ink)
    val horizontal = overlap.width / minOf(bounds.width, ink.width)
    val vertical = overlap.height / minOf(bounds.height, ink.height)
    return 1f - (horizontal * vertical / FULL_UNMATCHED_FADE_OVERLAP).coerceIn(0f, 1f)
}
