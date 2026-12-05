package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MIN_ROTATION_WIDTH_MATCH = 0.84f
private const val MIN_ROTATION_HEIGHT_MATCH = 0.87f
private const val MIN_RELATIVE_ROTATION_BASELINE = 0.55f
private const val MAX_RELATIVE_ROTATION_BASELINE = 1.10f
private const val MAX_ROTATION_BASELINE_SHIFT = 0.38f
private const val MAX_ROTATED_MASK_DIFFERENCE = 0.25f
private const val MIN_ROTATED_MASK_IMPROVEMENT = 0.17f
private const val ROTATION_DISTANCE_LIMIT = 4f
private const val ROTATION_SHAPE_INTERVALS = 32

internal fun acceptsGlyphRotation(
    sourceInk: Rect,
    destinationInk: Rect,
    sourceBaseline: Float,
    destinationBaseline: Float,
    sourceMask: FloatArray,
    destinationMask: FloatArray,
): Boolean {
    if (minOf(sourceInk.width, destinationInk.width) < maxOf(sourceInk.width, destinationInk.width) * MIN_ROTATION_WIDTH_MATCH) return false
    if (minOf(sourceInk.height, destinationInk.height) < maxOf(sourceInk.height, destinationInk.height) * MIN_ROTATION_HEIGHT_MATCH) return false
    val sourceBaselinePosition = (sourceBaseline - sourceInk.top) / sourceInk.height
    val destinationBaselinePosition = (destinationBaseline - destinationInk.top) / destinationInk.height
    val baselineRange = MIN_RELATIVE_ROTATION_BASELINE..MAX_RELATIVE_ROTATION_BASELINE
    if (sourceBaselinePosition !in baselineRange || destinationBaselinePosition !in baselineRange) return false
    if (abs(sourceBaselinePosition - destinationBaselinePosition) > MAX_ROTATION_BASELINE_SHIFT) return false

    val rotated = maskDifference(sourceMask, destinationMask.reversedArray())
    if (rotated > MAX_ROTATED_MASK_DIFFERENCE) return false
    return maskDifference(sourceMask, destinationMask) - rotated >= MIN_ROTATED_MASK_IMPROVEMENT
}

internal fun prepareGlyphRotation(
    sourceInk: Rect,
    destinationInk: Rect,
    sourceSlot: Size,
    destinationSlot: Size,
    maskWidth: Int,
    maskHeight: Int,
    maskBorder: Int,
    sourceCoverage: FloatArray,
    destinationCoverage: FloatArray,
    forward: Boolean,
): GlyphRotation {
    val startCoverage = if (forward) sourceCoverage else destinationCoverage
    val endCoverage = (if (forward) destinationCoverage else sourceCoverage).reversedArray()
    val width = maskWidth + 2 * maskBorder
    val height = maskHeight + 2 * maskBorder
    val startDistance = signedDistance(startCoverage, width, height, ROTATION_DISTANCE_LIMIT)
    val endDistance = signedDistance(endCoverage, width, height, ROTATION_DISTANCE_LIMIT)
    val coverage = FloatArray(width * height)
    val frames = buildList {
        add(alphaTexture(width, height, startCoverage))
        for (step in 1 until ROTATION_SHAPE_INTERVALS) {
            val progress = step.toFloat() / ROTATION_SHAPE_INTERVALS
            for (index in coverage.indices) {
                coverage[index] = (0.5f + lerp(startDistance[index], endDistance[index], progress)).coerceIn(0f, 1f)
            }
            add(alphaTexture(width, height, coverage))
        }
        add(alphaTexture(width, height, endCoverage))
    }
    return GlyphRotation(
        startInk = if (forward) sourceInk else destinationInk,
        endInk = if (forward) destinationInk else sourceInk,
        startSlot = if (forward) sourceSlot else destinationSlot,
        endSlot = if (forward) destinationSlot else sourceSlot,
        maskWidth = maskWidth,
        maskHeight = maskHeight,
        frames = frames,
        forward = forward,
    )
}

internal class GlyphRotation(
    private val startInk: Rect,
    private val endInk: Rect,
    private val startSlot: Size,
    private val endSlot: Size,
    private val maskWidth: Int,
    private val maskHeight: Int,
    private val frames: List<ImageBitmap>,
    private val forward: Boolean,
) {
    private var lastColor = Color.Unspecified
    private var tint: ColorFilter? = null

    fun draw(
        scope: DrawScope,
        motion: Float,
        origin: Offset,
        color: Color,
    ) = with(scope) {
        if (lastColor != color) {
            lastColor = color
            tint = ColorFilter.tint(color)
        }
        val progress = if (forward) motion else 1f - motion
        val frame = frames[(progress * frames.lastIndex).roundToInt()]
        val inkWidth = lerp(startInk.width, endInk.width, progress)
        val inkHeight = lerp(startInk.height, endInk.height, progress)
        val slotWidth = lerp(startSlot.width, endSlot.width, progress)
        val slotHeight = lerp(startSlot.height, endSlot.height, progress)
        val radians = PI * progress
        val cosine = abs(cos(radians)).toFloat()
        val sine = abs(sin(radians)).toFloat()
        val rotatedWidth = cosine * inkWidth + sine * inkHeight
        val rotatedHeight = sine * inkWidth + cosine * inkHeight
        val fit = minOf(1f, slotWidth / rotatedWidth, slotHeight / rotatedHeight)
        val halfWidth = (rotatedWidth * fit / 2f).coerceAtMost(slotWidth / 2f)
        val halfHeight = (rotatedHeight * fit / 2f).coerceAtMost(slotHeight / 2f)
        val centerX = lerp(startInk.center.x, endInk.center.x, progress).coerceIn(halfWidth, slotWidth - halfWidth)
        val centerY = lerp(startInk.center.y, endInk.center.y, progress).coerceIn(halfHeight, slotHeight - halfHeight)
        clipRect(origin.x, origin.y, origin.x + slotWidth, origin.y + slotHeight) {
            withTransform({
                translate(origin.x + centerX, origin.y + centerY)
                rotate(180f * progress, pivot = Offset.Zero)
                scale(inkWidth * fit / maskWidth, inkHeight * fit / maskHeight, pivot = Offset.Zero)
                translate(-frame.width / 2f, -frame.height / 2f)
            }) {
                drawImage(
                    image = frame,
                    srcSize = IntSize(frame.width, frame.height),
                    colorFilter = tint,
                    filterQuality = FilterQuality.Low,
                )
            }
        }
    }
}
