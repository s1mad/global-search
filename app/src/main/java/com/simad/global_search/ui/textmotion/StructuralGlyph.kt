package com.simad.global_search.ui.textmotion

import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val STRUCTURAL_MASK_SIDE = 64
internal const val STRUCTURAL_MASK_BORDER = 2
private const val PADDED_SIDE = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER

internal fun sharesGlyphRing(
    withTail: FloatArray,
    withoutTail: FloatArray,
    tailExtendsPastRing: Boolean,
): Boolean {
    var ringInk = 0f
    var ringDifference = 0f
    var tailDifference = 0f
    for (y in 0 until STRUCTURAL_MASK_SIDE) {
        for (x in 0 until STRUCTURAL_MASK_SIDE) {
            val index = (y + STRUCTURAL_MASK_BORDER) * PADDED_SIDE + x + STRUCTURAL_MASK_BORDER
            val old = withTail[index]
            val new = withoutTail[index]
            if (x >= STRUCTURAL_MASK_SIDE * 0.32f && y >= STRUCTURAL_MASK_SIDE * 0.53f) {
                tailDifference += (old - new).coerceAtLeast(0f)
            } else {
                ringInk += maxOf(old, new)
                ringDifference += abs(old - new)
            }
        }
    }
    val upper = inkRuns(withTail, rowAt(0.35f))
    val lower = inkRuns(withoutTail, rowAt(0.65f))
    return upper.size == 2 && upper.separation > 0.28f &&
        lower.size == 2 && lower.separation > 0.28f &&
        ringInk > 0f && ringDifference / ringInk <= 0.26f &&
        (tailExtendsPastRing || tailDifference >= ringInk * 0.025f)
}

internal fun sharesGlyphArchStems(
    doubleArch: FloatArray,
    singleArch: FloatArray,
): Boolean {
    if (!hasGlyphRoof(doubleArch, 3) || !hasGlyphRoof(singleArch, 2)) return false
    return (3..8).count { step ->
        val row = rowAt(0.45f + step * 0.05f)
        val oldStems = inkRuns(doubleArch, row)
        val newStems = inkRuns(singleArch, row)
        oldStems.size == 3 && newStems.size == 2 &&
            stemsAlign(oldStems.first(), newStems.first()) &&
            stemsAlign(oldStems.last(), newStems.last())
    } >= 4
}

internal fun archMorphProgress(
    progress: Float,
    x: Float,
    y: Float,
    sourceIsDoubleArch: Boolean,
): Float {
    val forward = if (sourceIsDoubleArch) progress else 1f - progress
    val centerWeight = (1f - abs(x - 0.5f) / 0.25f).coerceAtLeast(0f)
    val stemWeight = ((y - 0.25f) / 0.65f).coerceIn(0f, 1f)
    val retracting = forward + forward * (1f - forward) * centerWeight * stemWeight
    return if (sourceIsDoubleArch) retracting else 1f - retracting
}

private fun hasGlyphRoof(
    mask: FloatArray,
    stemCount: Int,
): Boolean {
    val lower = inkRuns(mask, rowAt(0.65f))
    if (lower.size != stemCount) return false
    return lower.zipWithNext().all { (left, right) ->
        val gapCenter = ((left.right + right.left) / 2f).roundToInt()
        (0..rowAt(0.35f)).any { row -> mask[row * PADDED_SIDE + gapCenter] >= 0.5f }
    }
}

internal fun sharesGlyphShelves(
    first: FloatArray,
    second: FloatArray,
): Boolean {
    val firstShelves = shelfHeights(first) ?: return false
    val secondShelves = shelfHeights(second) ?: return false
    val stems = (2..8).count { step ->
        val row = rowAt(step * 0.1f)
        val old = inkRuns(first, row).firstOrNull()
        val new = inkRuns(second, row).firstOrNull()
        old != null && new != null && stemsAlign(old, new)
    }
    return stems >= 4 &&
        abs(firstShelves.first - secondShelves.first) <= STRUCTURAL_MASK_SIDE * 0.14f &&
        abs(firstShelves.second - secondShelves.second) <= STRUCTURAL_MASK_SIDE * 0.14f
}

private fun shelfHeights(
    mask: FloatArray,
): Pair<Int, Int>? {
    fun rowsWithShelf(
        from: Float,
        to: Float,
        minimumWidth: Float,
    ): List<Int> = (rowAt(from)..rowAt(to)).filter { row ->
        val run = inkRuns(mask, row).firstOrNull() ?: return@filter false
        run.left <= PADDED_SIDE * 0.42f && run.width >= STRUCTURAL_MASK_SIDE * minimumWidth
    }

    val top = rowsWithShelf(0f, 0.23f, 0.52f)
    val middle = rowsWithShelf(0.33f, 0.68f, 0.41f)
    if (top.size < 2 || middle.size < 2) return null
    return top[top.size / 2] to middle[middle.size / 2]
}

private fun stemsAlign(
    first: InkRun,
    second: InkRun,
): Boolean = abs(first.center - second.center) <= STRUCTURAL_MASK_SIDE * 0.18f &&
    minOf(first.width, second.width) >= maxOf(first.width, second.width) * 0.36f

internal class GlyphDiagonals private constructor(
    private val valleyRows: List<Pair<InkRun, InkRun>?>,
    private val crossedRows: List<Pair<InkRun, InkRun>?>,
) {
    fun fill(
        output: FloatArray,
        progress: Float,
        sourceIsValley: Boolean,
    ) {
        val fraction = if (sourceIsValley) progress else 1f - progress
        for (row in 0 until PADDED_SIDE) {
            val valley = valleyRows[row]
            val crossed = crossedRows[row]
            val a = lerpRun(valley?.first, crossed?.first, fraction)
            val b = lerpRun(valley?.second, crossed?.second, fraction)
            for (x in 0 until PADDED_SIDE) {
                output[row * PADDED_SIDE + x] = maxOf(a?.coverageAt(x) ?: 0f, b?.coverageAt(x) ?: 0f)
            }
        }
    }

    companion object {
        fun create(
            valley: FloatArray,
            crossed: FloatArray,
        ): GlyphDiagonals? {
            val v = List(PADDED_SIDE) { inkRuns(valley, it) }
            val x = List(PADDED_SIDE) { inkRuns(crossed, it) }
            val upper = rowAt(0.15f)
            val middle = rowAt(0.46f)
            val bottom = rowAt(0.87f)
            val vUpper = v[upper]
            val vMiddle = v[middle]
            val xUpper = x[upper]
            val xBottom = x[bottom]
            if (vUpper.size != 2 || vMiddle.size != 2 || xUpper.size != 2 || xBottom.size != 2) return null
            if (vUpper.separation < 0.29f || xUpper.separation < 0.28f || xBottom.separation < 0.23f) return null
            if (v[middle].separation - v[bottom].separation < 0.08f) return null
            if (vUpper.separation - vMiddle.separation < 0.13f ||
                vMiddle[0].center <= vUpper[0].center || vMiddle[1].center >= vUpper[1].center
            ) {
                return null
            }
            val junction = (rowAt(0.32f)..rowAt(0.66f)).filter { x[it].size == 1 }
            if (junction.size < 2) return null
            val crossing = (junction.first() + junction.last()) / 2
            val xAtJunction = x[crossing].singleOrNull() ?: return null
            if (xAtJunction.center <= maxOf(xUpper[0].center, xBottom[0].center) ||
                xAtJunction.center >= minOf(xUpper[1].center, xBottom[1].center)
            ) {
                return null
            }

            return GlyphDiagonals(
                v.map { runs -> runs.asDiagonals(vMiddle[0].width, vMiddle[1].width) },
                x.mapIndexed { row, runs ->
                    val widths = if (row <= crossing) xUpper else xBottom
                    runs.asDiagonals(widths[0].width, widths[1].width)?.let { (left, right) ->
                        if (row <= crossing) left to right else right to left
                    }
                },
            )
        }
    }
}

private data class InkRun(
    val left: Float,
    val right: Float,
) {
    val width: Float get() = right - left
    val center: Float get() = (left + right) / 2f

    fun coverageAt(pixel: Int): Float = (0.5f + minOf(pixel - left, right - pixel)).coerceIn(0f, 1f)
}

private val List<InkRun>.separation: Float
    get() = if (size >= 2) (last().left - first().right) / STRUCTURAL_MASK_SIDE else 0f

private fun List<InkRun>.asDiagonals(
    leftWidth: Float,
    rightWidth: Float,
): Pair<InkRun, InkRun>? {
    val first = firstOrNull() ?: return null
    if (size > 1) return first to last()
    val left = InkRun(first.left, maxOf(first.center, first.left + leftWidth).coerceAtMost(first.right))
    val right = InkRun(minOf(first.center, first.right - rightWidth).coerceAtLeast(first.left), first.right)
    return left to right
}

private fun lerpRun(
    old: InkRun?,
    new: InkRun?,
    fraction: Float,
): InkRun? {
    if (old == null && new == null) return null
    val start = old ?: InkRun(checkNotNull(new).center, new.center)
    val end = new ?: InkRun(start.center, start.center)
    return InkRun(lerp(start.left, end.left, fraction), lerp(start.right, end.right, fraction))
}

private fun inkRuns(
    mask: FloatArray,
    row: Int,
): List<InkRun> = buildList {
    var last = 0f
    var start = 0f
    for (x in 0 until PADDED_SIDE) {
        val coverage = mask[row * PADDED_SIDE + x]
        if ((last >= 0.5f) != (coverage >= 0.5f)) {
            val edge = x - 1 + (0.5f - last) / (coverage - last)
            if (coverage >= 0.5f) {
                start = edge
            } else if (edge - start >= 1f) {
                add(InkRun(start, edge))
            }
        }
        last = coverage
    }
    if (last >= 0.5f) add(InkRun(start, PADDED_SIDE - 0.5f))
}

private fun rowAt(fraction: Float): Int = STRUCTURAL_MASK_BORDER + ((STRUCTURAL_MASK_SIDE - 1) * fraction).roundToInt()
