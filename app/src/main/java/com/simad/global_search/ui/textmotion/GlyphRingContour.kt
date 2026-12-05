package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs

private const val MIN_ASPECT_MATCH = 0.72f
private const val MAX_SHAPE_DIFFERENCE = 0.30f
private const val MAX_RING_BASELINE_DIFFERENCE = 0.12f
private const val RESIZED_INK_HEIGHT_RATIO = 0.9f
private const val MASK_WIDTH = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER
private const val UNVISITED: Byte = 0
private const val EXTERIOR: Byte = 1
private const val COUNTER: Byte = 2
private const val MIN_COUNTER_PIXELS = STRUCTURAL_MASK_SIDE * STRUCTURAL_MASK_SIDE / 16
private const val MAX_COUNTER_SHIFT = STRUCTURAL_MASK_SIDE * 0.1f
private const val MAX_OUTLINE_DIFFERENCE = 0.14f

internal fun hasResizedInkHeight(
    first: Rect,
    second: Rect,
): Boolean = minOf(first.height, second.height) < maxOf(first.height, second.height) * RESIZED_INK_HEIGHT_RATIO

internal class GlyphSilhouette(
    private val bounds: Rect,
    private val coverage: FloatArray,
) {
    private val ring by lazy { GlyphRingContour.from(coverage) }

    fun matches(
        other: GlyphSilhouette,
        baseline: Float,
        otherBaseline: Float,
    ): Boolean {
        val aspect = bounds.width / bounds.height
        val otherAspect = other.bounds.width / other.bounds.height
        if (minOf(aspect, otherAspect) < maxOf(aspect, otherAspect) * MIN_ASPECT_MATCH) return false
        if (maskDifference(coverage, other.coverage) <= MAX_SHAPE_DIFFERENCE) return true
        if (!hasResizedInkHeight(bounds, other.bounds)) return false
        val bottomDifference = abs((bounds.bottom - baseline) - (other.bounds.bottom - otherBaseline))
        if (bottomDifference > maxOf(bounds.height, other.bounds.height) * MAX_RING_BASELINE_DIFFERENCE) return false
        val first = ring ?: return false
        val second = other.ring ?: return false
        return first.matches(second)
    }
}

private class GlyphRingContour(
    private val regions: ByteArray,
    private val counterX: Float,
    private val counterY: Float,
) {
    fun matches(other: GlyphRingContour): Boolean {
        if (abs(counterX - other.counterX) > MAX_COUNTER_SHIFT || abs(counterY - other.counterY) > MAX_COUNTER_SHIFT) return false
        var union = 0
        var difference = 0
        for (index in regions.indices) {
            val first = regions[index] != EXTERIOR
            val second = other.regions[index] != EXTERIOR
            if (first || second) union++
            if (first != second) difference++
        }
        return difference <= union * MAX_OUTLINE_DIFFERENCE
    }

    companion object {
        fun from(mask: FloatArray): GlyphRingContour? {
            val regions = ByteArray(mask.size)
            val queue = IntArray(mask.size)

            fun markBackground(
                start: Int,
                region: Byte,
            ): Int {
                var tail = 0

                fun enqueue(index: Int) {
                    if (regions[index] != UNVISITED || mask[index] >= 0.5f) return
                    regions[index] = region
                    queue[tail++] = index
                }

                enqueue(start)
                var head = 0
                while (head < tail) {
                    val index = queue[head++]
                    val x = index % MASK_WIDTH
                    if (x > 0) enqueue(index - 1)
                    if (x + 1 < MASK_WIDTH) enqueue(index + 1)
                    if (index >= MASK_WIDTH) enqueue(index - MASK_WIDTH)
                    if (index + MASK_WIDTH < mask.size) enqueue(index + MASK_WIDTH)
                }
                return tail
            }

            markBackground(0, EXTERIOR)
            val center = MASK_WIDTH / 2 * (MASK_WIDTH + 1)
            val counterSize = markBackground(center, COUNTER)
            if (counterSize < MIN_COUNTER_PIXELS) return null
            if (mask.indices.any { regions[it] == UNVISITED && mask[it] < 0.5f }) return null

            var x = 0
            var y = 0
            for (index in 0 until counterSize) {
                x += queue[index] % MASK_WIDTH
                y += queue[index] / MASK_WIDTH
            }
            return GlyphRingContour(regions, x.toFloat() / counterSize, y.toFloat() / counterSize)
        }
    }
}
