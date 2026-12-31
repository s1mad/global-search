package com.simad.global_search.ui.textmotion

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val RASTER_SCALE = 2f
private const val MIN_INK_ALPHA = 8
private const val MAX_RASTER_SIDE = 240
private const val MAX_LAYOUT_COMPARISON_PIXELS = 250_000L
private const val MAX_MASK_SIDE = 160
private const val SHAPE_INTERVALS = 20
private const val DIAGONAL_DISTANCE = 1.4142135f
private const val DISTANCE_LIMIT = 4f
private const val MAX_EQUIVALENT_DIFFERENCE = 0.025f
private const val EQUIVALENT_INK_TOLERANCE = 0.5f
private const val MAX_DISCOVERED_DIFFERENCE = 0.20f
private const val MAX_DIACRITIC_DIFFERENCE = 0.24f
private const val MIN_DISCOVERED_WIDTH_MATCH = 0.79f
private const val MIN_DISCOVERED_HEIGHT_MATCH = 0.89f

internal class GlyphTween(
    private val sourceInk: Rect,
    private val destinationInk: Rect,
    private val maskWidth: Int,
    private val maskHeight: Int,
    private val frames: List<ImageBitmap>,
    val hasEquivalentSilhouette: Boolean,
    private val fold: GlyphFold? = null,
    private val sourceIsWide: Boolean = false,
    private val rotation: GlyphRotation? = null,
) {
    private val layerPaint = Paint()
    private var lastColor = Color.Unspecified
    private var tint: ColorFilter? = null

    val changesInkHeight: Boolean
        get() = hasResizedInkHeight(sourceInk, destinationInk)

    fun inkBounds(
        origin: Offset,
        motion: Float,
    ): Rect = Rect(
        lerp(sourceInk.left, destinationInk.left, motion) + origin.x,
        lerp(sourceInk.top, destinationInk.top, motion) + origin.y,
        lerp(sourceInk.right, destinationInk.right, motion) + origin.x,
        lerp(sourceInk.bottom, destinationInk.bottom, motion) + origin.y,
    )

    fun draw(
        scope: DrawScope,
        motion: Float,
        origin: Offset,
        color: Color,
    ) = with(scope) {
        if (rotation != null) {
            rotation.draw(this, motion, origin, color)
            return@with
        }
        val ink = inkBounds(origin, motion)
        val scaleX = ink.width / maskWidth
        val scaleY = ink.height / maskHeight
        val x = ink.left - STRUCTURAL_MASK_BORDER * scaleX
        val y = ink.top - STRUCTURAL_MASK_BORDER * scaleY
        withTransform({
            translate(x, y)
            scale(scaleX, scaleY, pivot = Offset.Zero)
        }) {
            if (fold != null && motion > 0f && motion < 1f) {
                fold.draw(this, motion, color, sourceIsWide)
            } else {
                drawFrames(motion, color)
            }
        }
    }

    private fun DrawScope.drawFrames(
        progress: Float,
        color: Color,
    ) {
        if (lastColor != color) {
            lastColor = color
            tint = ColorFilter.tint(color)
        }
        val position = progress * frames.lastIndex
        val index = position.toInt()
        val blend = position - index
        val frame = frames[index]
        if (blend == 0f || index == frames.lastIndex) {
            drawMask(frame)
        } else {
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(0f, 0f, frame.width.toFloat(), frame.height.toFloat()), layerPaint)
            try {
                drawMask(frame, alpha = 1f - blend, blendMode = BlendMode.Plus)
                drawMask(frames[index + 1], alpha = blend, blendMode = BlendMode.Plus)
            } finally {
                canvas.restore()
            }
        }
    }

    private fun DrawScope.drawMask(
        image: ImageBitmap,
        alpha: Float = 1f,
        blendMode: BlendMode = BlendMode.SrcOver,
    ) {
        drawImage(
            image = image,
            srcSize = IntSize(image.width, image.height),
            alpha = alpha,
            colorFilter = tint,
            blendMode = blendMode,
            filterQuality = FilterQuality.Low,
        )
    }
}

internal class GlyphMorpher(
    private val source: TextLayoutResult,
    private val destination: TextLayoutResult,
    private val density: Density,
    private val layoutDirection: LayoutDirection,
) {
    private val sourceRasters = mutableMapOf<Rect, Lazy<GlyphRaster?>>()
    private val destinationRasters = mutableMapOf<Rect, Lazy<GlyphRaster?>>()
    private val folds = mutableMapOf<Pair<Rect, Rect>, Lazy<GlyphFold?>>()
    private val diagonals = mutableMapOf<Pair<Rect, Rect>, GlyphDiagonals?>()

    fun hasIdenticalLayout(
        width: Int,
        height: Int,
    ): Boolean {
        if (width.toLong() * height > MAX_LAYOUT_COMPARISON_PIXELS) return false
        val bounds = Rect(0f, 0f, width.toFloat(), height.toFloat())
        val old = rasterPixels(source, bounds, width, height, density, layoutDirection)
        val new = rasterPixels(destination, bounds, width, height, density, layoutDirection)
        return old.contentEquals(new)
    }

    fun accepts(
        sourceBounds: Rect,
        destinationBounds: Rect,
        sourceBaseline: Float,
        destinationBaseline: Float,
        kind: OpticalPairKind,
        sourceIsReference: Boolean,
        competesWithExact: Boolean,
        isolateRing: Boolean = false,
    ): Boolean {
        val old = sourceRaster(sourceBounds)?.forMorph(isolateRing) ?: return false
        val new = destinationRaster(destinationBounds)?.forMorph(isolateRing) ?: return false
        return when (kind) {
            OpticalPairKind.Approximate -> {
                !competesWithExact ||
                    acceptsAligned(old, new, sourceBaseline - sourceBounds.top, destinationBaseline - destinationBounds.top, kind)
            }

            OpticalPairKind.Silhouette -> {
                old.silhouetteGeometry.matches(new.silhouetteGeometry, sourceBaseline - sourceBounds.top, destinationBaseline - destinationBounds.top)
            }

            OpticalPairKind.Fold -> {
                glyphFold(sourceBounds, destinationBounds, old, new, sourceIsReference) != null
            }

            OpticalPairKind.Tail -> {
                val oldBaseline = sourceBaseline - sourceBounds.top
                val newBaseline = destinationBaseline - destinationBounds.top
                if (sourceIsReference) sharesRing(old, new, oldBaseline, newBaseline) else sharesRing(new, old, newBaseline, oldBaseline)
            }

            OpticalPairKind.Arch -> {
                val doubleArch = if (sourceIsReference) old else new
                val singleArch = if (sourceIsReference) new else old
                sharesGlyphArchStems(doubleArch.silhouette, singleArch.silhouette)
            }

            OpticalPairKind.Diagonals -> {
                glyphDiagonals(sourceBounds, destinationBounds, old, new, sourceIsReference) != null
            }

            OpticalPairKind.Shelves -> {
                sharesGlyphShelves(old.silhouette, new.silhouette)
            }

            OpticalPairKind.Rotate -> {
                old.isolated === old && new.isolated === new && acceptsGlyphRotation(
                    old.inkRect,
                    new.inkRect,
                    sourceBaseline - sourceBounds.top,
                    destinationBaseline - destinationBounds.top,
                    old.silhouette,
                    new.silhouette,
                )
            }

            OpticalPairKind.Discovered, OpticalPairKind.Diacritic -> {
                acceptsAligned(
                    old,
                    new,
                    sourceBaseline - sourceBounds.top,
                    destinationBaseline - destinationBounds.top,
                    kind,
                )
            }
        }
    }

    fun prepare(
        sourceBounds: Rect,
        destinationBounds: Rect,
        sourceBaseline: Float,
        destinationBaseline: Float,
        kind: OpticalPairKind,
        sourceIsReference: Boolean,
        isolateRing: Boolean = false,
    ): GlyphTween? {
        val source = sourceRaster(sourceBounds) ?: return null
        val destination = destinationRaster(destinationBounds) ?: return null
        val old = source.forMorph(isolateRing) ?: return null
        val new = destination.forMorph(isolateRing) ?: return null
        if (kind == OpticalPairKind.Fold) {
            val fold = glyphFold(sourceBounds, destinationBounds, old, new, sourceIsReference) ?: return null
            val oldInk = old.isolated ?: return null
            val newInk = new.isolated ?: return null
            val side = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER
            val frames = listOf(alphaTexture(side, side, oldInk.silhouette), alphaTexture(side, side, newInk.silhouette))
            return GlyphTween(oldInk.inkRect, newInk.inkRect, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE, frames, false, fold, sourceIsReference)
        }
        if (kind == OpticalPairKind.Diagonals) {
            val strokes = glyphDiagonals(sourceBounds, destinationBounds, old, new, sourceIsReference) ?: return null
            val side = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER
            val coverage = FloatArray(side * side)
            val frames = buildList {
                add(alphaTexture(side, side, old.silhouette))
                for (step in 1 until SHAPE_INTERVALS) {
                    strokes.fill(coverage, step.toFloat() / SHAPE_INTERVALS, sourceIsReference)
                    add(alphaTexture(side, side, coverage))
                }
                add(alphaTexture(side, side, new.silhouette))
            }
            return GlyphTween(old.inkRect, new.inkRect, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE, frames, false)
        }
        if (kind == OpticalPairKind.Rotate) {
            val rotation = prepareGlyphRotation(
                old.inkRect,
                new.inkRect,
                sourceBounds.size,
                destinationBounds.size,
                STRUCTURAL_MASK_SIDE,
                STRUCTURAL_MASK_SIDE,
                STRUCTURAL_MASK_BORDER,
                old.silhouette,
                new.silhouette,
                sourceIsReference,
            )
            return GlyphTween(old.inkRect, new.inkRect, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE, emptyList(), false, rotation = rotation)
        }
        return prepareGlyphTween(
            old,
            new,
            sourceBaseline - sourceBounds.top,
            destinationBaseline - destinationBounds.top,
            kind,
            sourceIsReference,
            needsRasterDrawing = old !== source || new !== destination,
        )
    }

    private fun glyphDiagonals(
        sourceBounds: Rect,
        destinationBounds: Rect,
        old: GlyphRaster,
        new: GlyphRaster,
        sourceIsValley: Boolean,
    ): GlyphDiagonals? = diagonals.getOrPut(sourceBounds to destinationBounds) {
        if (sourceIsValley) GlyphDiagonals.create(old.silhouette, new.silhouette) else GlyphDiagonals.create(new.silhouette, old.silhouette)
    }

    private fun glyphFold(
        sourceBounds: Rect,
        destinationBounds: Rect,
        old: GlyphRaster,
        new: GlyphRaster,
        sourceIsWide: Boolean,
    ): GlyphFold? = folds
        .getOrPut(sourceBounds to destinationBounds) {
            lazy {
                val side = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER
                val wide = (if (sourceIsWide) old else new).isolated
                val narrow = (if (sourceIsWide) new else old).isolated
                if (wide == null || narrow == null) null else prepareGlyphFold(wide.silhouette, narrow.silhouette, side, side, STRUCTURAL_MASK_BORDER)
            }
        }.value

    private fun sourceRaster(bounds: Rect): GlyphRaster? = sourceRasters.getOrPut(bounds) { lazy { rasterizeGlyph(source, bounds, density, layoutDirection) } }.value

    private fun destinationRaster(bounds: Rect): GlyphRaster? = destinationRasters.getOrPut(bounds) { lazy { rasterizeGlyph(destination, bounds, density, layoutDirection) } }.value
}

private fun sharesRing(
    withTail: GlyphRaster,
    withoutTail: GlyphRaster,
    tailBaseline: Float,
    ringBaseline: Float,
): Boolean {
    if (minOf(withTail.inkRect.width, withoutTail.inkRect.width) <
        maxOf(withTail.inkRect.width, withoutTail.inkRect.width) * MIN_DISCOVERED_WIDTH_MATCH
    ) {
        return false
    }
    val ringBottom = tailBaseline + (withoutTail.inkRect.bottom - ringBaseline)
    val oldRing = Rect(withTail.inkRect.left, withTail.inkRect.top, withTail.inkRect.right, ringBottom)
    if (abs(oldRing.height - withoutTail.inkRect.height) > withoutTail.inkRect.height * 0.14f) return false
    val cropped = withTail.normalized(oldRing, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE)
    return sharesGlyphRing(cropped, withoutTail.silhouette, withTail.inkRect.bottom - ringBottom >= withoutTail.inkRect.height * 0.03f)
}

private fun acceptsAligned(
    old: GlyphRaster,
    new: GlyphRaster,
    oldBaseline: Float,
    newBaseline: Float,
    kind: OpticalPairKind,
): Boolean {
    if (minOf(old.inkRect.width, new.inkRect.width) < maxOf(old.inkRect.width, new.inkRect.width) * MIN_DISCOVERED_WIDTH_MATCH) return false
    val diacritic = kind == OpticalPairKind.Diacritic
    val maxHeight = maxOf(old.inkRect.height, new.inkRect.height)
    if (!diacritic && minOf(old.inkRect.height, new.inkRect.height) < maxHeight * MIN_DISCOVERED_HEIGHT_MATCH) return false
    if (!diacritic && abs((old.inkRect.bottom - oldBaseline) - (new.inkRect.bottom - newBaseline)) > maxHeight * 0.1f) return false
    val alignment = bestAlignedSampling(old, new, oldBaseline, newBaseline)
    val maxDifference = if (diacritic) MAX_DIACRITIC_DIFFERENCE else MAX_DISCOVERED_DIFFERENCE
    return alignment.difference <= maxDifference
}

private data class GlyphAlignment(
    val oldInk: Rect,
    val newInk: Rect,
    val difference: Float,
)

private fun bestAlignedSampling(
    old: GlyphRaster,
    new: GlyphRaster,
    oldBaseline: Float,
    newBaseline: Float,
): GlyphAlignment {
    val relativeTop = minOf(old.inkRect.top - oldBaseline, new.inkRect.top - newBaseline)
    val relativeBottom = maxOf(old.inkRect.bottom - oldBaseline, new.inkRect.bottom - newBaseline)
    val oldSampling = Rect(old.inkRect.left, oldBaseline + relativeTop, old.inkRect.right, oldBaseline + relativeBottom)
    val newSampling = Rect(new.inkRect.left, newBaseline + relativeTop, new.inkRect.right, newBaseline + relativeBottom)
    val width = maxOf(old.inkRect.width, new.inkRect.width)

    fun measure(
        first: Rect,
        second: Rect,
    ): GlyphAlignment {
        val oldAligned = old.normalized(first, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE)
        val newAligned = new.normalized(second, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE)
        return GlyphAlignment(first, second, maskDifference(oldAligned, newAligned))
    }

    val scaled = measure(oldSampling, newSampling)
    if (old.inkRect.width == new.inkRect.width) return scaled
    val leftAligned = measure(
        Rect(oldSampling.left, oldSampling.top, oldSampling.left + width, oldSampling.bottom),
        Rect(newSampling.left, newSampling.top, newSampling.left + width, newSampling.bottom),
    )
    val rightAligned = measure(
        Rect(oldSampling.right - width, oldSampling.top, oldSampling.right, oldSampling.bottom),
        Rect(newSampling.right - width, newSampling.top, newSampling.right, newSampling.bottom),
    )
    return minOf(scaled, leftAligned, rightAligned, compareBy { it.difference })
}

private fun prepareGlyphTween(
    old: GlyphRaster,
    new: GlyphRaster,
    oldBaseline: Float,
    newBaseline: Float,
    kind: OpticalPairKind,
    sourceIsReference: Boolean,
    needsRasterDrawing: Boolean,
): GlyphTween {
    val relativeTop = minOf(old.inkRect.top - oldBaseline, new.inkRect.top - newBaseline)
    val relativeBottom = maxOf(old.inkRect.bottom - oldBaseline, new.inkRect.bottom - newBaseline)

    fun samplingRect(
        raster: GlyphRaster,
        baseline: Float,
    ): Rect {
        if (kind == OpticalPairKind.Silhouette) return raster.inkRect
        return Rect(raster.inkRect.left, baseline + relativeTop, raster.inkRect.right, baseline + relativeBottom)
    }

    val alignment = if (kind == OpticalPairKind.Discovered || kind == OpticalPairKind.Diacritic) {
        bestAlignedSampling(old, new, oldBaseline, newBaseline)
    } else {
        null
    }
    val oldInk = alignment?.oldInk ?: samplingRect(old, oldBaseline)
    val newInk = alignment?.newInk ?: samplingRect(new, newBaseline)
    val inkWidth = ceil(maxOf(oldInk.width * old.scaleX, newInk.width * new.scaleX)).toInt()
    val inkHeight = ceil(maxOf(oldInk.height * old.scaleY, newInk.height * new.scaleY)).toInt()
    val probeWidth = inkWidth.coerceIn(1, STRUCTURAL_MASK_SIDE)
    val probeHeight = inkHeight.coerceIn(1, STRUCTURAL_MASK_SIDE)
    val oldProbe = old.normalized(oldInk, probeWidth, probeHeight)
    val newProbe = new.normalized(newInk, probeWidth, probeHeight)
    val equivalent = abs(oldInk.left - newInk.left) <= EQUIVALENT_INK_TOLERANCE &&
        abs(oldInk.width - newInk.width) <= EQUIVALENT_INK_TOLERANCE &&
        abs(oldInk.height - newInk.height) <= EQUIVALENT_INK_TOLERANCE &&
        abs((oldInk.top - oldBaseline) - (newInk.top - newBaseline)) <= EQUIVALENT_INK_TOLERANCE &&
        maskDifference(oldProbe, newProbe) <= MAX_EQUIVALENT_DIFFERENCE
    val maskWidth = inkWidth.coerceIn(1, MAX_MASK_SIDE)
    val maskHeight = inkHeight.coerceIn(1, MAX_MASK_SIDE)
    val width = maskWidth + 2 * STRUCTURAL_MASK_BORDER
    val height = maskHeight + 2 * STRUCTURAL_MASK_BORDER
    val sameDimensions = maskWidth == probeWidth && maskHeight == probeHeight
    val oldCoverage = if (sameDimensions) oldProbe else old.normalized(oldInk, maskWidth, maskHeight)
    val newCoverage = if (sameDimensions) newProbe else new.normalized(newInk, maskWidth, maskHeight)
    val sourceFrame = alphaTexture(width, height, oldCoverage)
    val destinationFrame = alphaTexture(width, height, newCoverage)
    if (equivalent) {
        return GlyphTween(
            oldInk,
            newInk,
            maskWidth,
            maskHeight,
            listOf(sourceFrame, destinationFrame),
            hasEquivalentSilhouette = !needsRasterDrawing,
        )
    }

    val distanceLimit = DISTANCE_LIMIT * maxOf(maskWidth, maskHeight, STRUCTURAL_MASK_SIDE) / STRUCTURAL_MASK_SIDE
    val oldDistance = signedDistance(oldCoverage, width, height, distanceLimit)
    val newDistance = signedDistance(newCoverage, width, height, distanceLimit)
    val coverage = FloatArray(width * height)
    val frames = buildList {
        add(sourceFrame)
        for (step in 1 until SHAPE_INTERVALS) {
            val progress = step.toFloat() / SHAPE_INTERVALS
            for (index in coverage.indices) {
                val shapeProgress = if (kind == OpticalPairKind.Arch) {
                    val x = (index % width - STRUCTURAL_MASK_BORDER).toFloat() / maskWidth
                    val y = (index / width - STRUCTURAL_MASK_BORDER).toFloat() / maskHeight
                    archMorphProgress(progress, x, y, sourceIsReference)
                } else {
                    progress
                }
                val distance = lerp(oldDistance[index], newDistance[index], shapeProgress)
                coverage[index] = (0.5f + distance).coerceIn(0f, 1f)
            }
            add(alphaTexture(width, height, coverage))
        }
        add(destinationFrame)
    }
    return GlyphTween(oldInk, newInk, maskWidth, maskHeight, frames, hasEquivalentSilhouette = false)
}

private fun rasterizeGlyph(
    layout: TextLayoutResult,
    bounds: Rect,
    density: Density,
    layoutDirection: LayoutDirection,
): GlyphRaster? {
    if (!bounds.width.isFinite() || !bounds.height.isFinite() || bounds.width <= 0f || bounds.height <= 0f) return null
    val width = ceil(bounds.width * RASTER_SCALE).toInt().coerceIn(1, MAX_RASTER_SIDE)
    val height = ceil(bounds.height * RASTER_SCALE).toInt().coerceIn(1, MAX_RASTER_SIDE)
    val scaleX = width / bounds.width
    val scaleY = height / bounds.height
    val pixels = rasterPixels(layout, bounds, width, height, density, layoutDirection)
    return glyphRaster(pixels, width, height, scaleX, scaleY)
}

internal fun glyphRaster(
    pixels: IntArray,
    width: Int,
    height: Int,
    scaleX: Float,
    scaleY: Float,
): GlyphRaster? {
    var left = width
    var top = height
    var right = 0
    var bottom = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            if ((pixels[y * width + x] ushr 24) <= MIN_INK_ALPHA) continue
            left = minOf(left, x)
            right = maxOf(right, x + 1)
            top = minOf(top, y)
            bottom = maxOf(bottom, y + 1)
        }
    }
    if (left >= right || top >= bottom) return null
    return GlyphRaster(
        pixels = pixels,
        width = width,
        height = height,
        scaleX = scaleX,
        scaleY = scaleY,
        inkRect = Rect(left / scaleX, top / scaleY, right / scaleX, bottom / scaleY),
    )
}

private fun largestConnectedInk(
    pixels: IntArray,
    width: Int,
): IntArray {
    val labels = IntArray(pixels.size)
    val queue = IntArray(pixels.size)
    var component = 0
    var bestComponent = 0
    var bestSize = 0
    var tail = 0

    fun enqueue(index: Int) {
        if (labels[index] != 0 || (pixels[index] ushr 24) <= MIN_INK_ALPHA) return
        labels[index] = component
        queue[tail++] = index
    }

    for (index in pixels.indices) {
        if (labels[index] != 0 || (pixels[index] ushr 24) <= MIN_INK_ALPHA) continue
        component++
        tail = 0
        enqueue(index)
        var head = 0
        while (head < tail) {
            val current = queue[head++]
            val x = current % width
            if (x > 0) enqueue(current - 1)
            if (x + 1 < width) enqueue(current + 1)
            if (current >= width) enqueue(current - width)
            if (current < pixels.size - width) enqueue(current + width)
        }
        if (tail > bestSize) {
            bestSize = tail
            bestComponent = component
        }
    }
    return if (component <= 1) pixels else IntArray(pixels.size) { if (labels[it] == bestComponent) pixels[it] else 0 }
}

private fun rasterPixels(
    layout: TextLayoutResult,
    bounds: Rect,
    width: Int,
    height: Int,
    density: Density,
    layoutDirection: LayoutDirection,
): IntArray {
    val pixels = IntArray(width * height)
    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        CanvasDrawScope().draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = Canvas(bitmap.asImageBitmap()),
            size = Size(width.toFloat(), height.toFloat()),
        ) {
            withTransform({
                scale(width / bounds.width, height / bounds.height, pivot = Offset.Zero)
                translate(-bounds.left, -bounds.top)
            }) {
                drawText(layout, color = Color.White, shadow = Shadow.None)
            }
        }
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    } finally {
        bitmap.recycle()
    }
    return pixels
}

internal class GlyphRaster(
    private val pixels: IntArray,
    private val width: Int,
    private val height: Int,
    val scaleX: Float,
    val scaleY: Float,
    val inkRect: Rect,
) {
    val silhouette by lazy { normalized(inkRect, STRUCTURAL_MASK_SIDE, STRUCTURAL_MASK_SIDE) }
    val silhouetteGeometry by lazy { GlyphSilhouette(inkRect, silhouette) }
    val isolated: GlyphRaster? by lazy {
        val isolatedPixels = largestConnectedInk(pixels, width)
        if (isolatedPixels === pixels) this else glyphRaster(isolatedPixels, width, height, scaleX, scaleY)
    }

    fun forMorph(isolateRing: Boolean): GlyphRaster? = if (isolateRing) isolated else this

    fun normalized(
        samplingRect: Rect,
        contentWidth: Int,
        contentHeight: Int,
    ): FloatArray {
        val paddedWidth = contentWidth + 2 * STRUCTURAL_MASK_BORDER
        val paddedHeight = contentHeight + 2 * STRUCTURAL_MASK_BORDER
        val stepX = samplingRect.width * scaleX / contentWidth
        val stepY = samplingRect.height * scaleY / contentHeight
        val left = samplingRect.left * scaleX
        val top = samplingRect.top * scaleY
        return FloatArray(paddedWidth * paddedHeight) { index ->
            val x = left + (index % paddedWidth - STRUCTURAL_MASK_BORDER + 0.5f) * stepX - 0.5f
            val y = top + (index / paddedWidth - STRUCTURAL_MASK_BORDER + 0.5f) * stepY - 0.5f
            val x0 = floor(x).toInt()
            val y0 = floor(y).toInt()
            val upper = lerp(coverageAt(x0, y0), coverageAt(x0 + 1, y0), x - x0)
            val lower = lerp(coverageAt(x0, y0 + 1), coverageAt(x0 + 1, y0 + 1), x - x0)
            lerp(upper, lower, y - y0)
        }
    }

    private fun coverageAt(
        x: Int,
        y: Int,
    ): Float = if (x in 0 until width && y in 0 until height) {
        (pixels[y * width + x] ushr 24) / 255f
    } else {
        0f
    }
}

internal fun maskDifference(
    old: FloatArray,
    new: FloatArray,
): Float {
    var ink = 0f
    var difference = 0f
    for (index in old.indices) {
        ink += maxOf(old[index], new[index])
        difference += abs(old[index] - new[index])
    }
    return if (ink > 0f) difference / ink else Float.POSITIVE_INFINITY
}

internal fun signedDistance(
    coverage: FloatArray,
    width: Int,
    height: Int,
    distanceLimit: Float,
): FloatArray {
    val far = (width + height).toFloat()
    val ink = FloatArray(coverage.size) { if (coverage[it] >= 0.5f) 0f else far }
    val space = FloatArray(coverage.size) { if (coverage[it] < 0.5f) 0f else far }
    propagateDistance(ink, width, height)
    propagateDistance(space, width, height)
    return FloatArray(coverage.size) { index ->
        val alpha = coverage[index]
        val signed = when {
            alpha <= 0f -> 0.5f - ink[index]
            alpha >= 1f -> space[index] - 0.5f
            else -> alpha - 0.5f
        }
        signed.coerceIn(-distanceLimit, distanceLimit)
    }
}

private fun propagateDistance(
    values: FloatArray,
    width: Int,
    height: Int,
) {
    for (y in 0 until height) {
        for (x in 0 until width) {
            val index = y * width + x
            var value = values[index]
            if (x > 0) value = minOf(value, values[index - 1] + 1f)
            if (y > 0) {
                value = minOf(value, values[index - width] + 1f)
                if (x > 0) value = minOf(value, values[index - width - 1] + DIAGONAL_DISTANCE)
                if (x + 1 < width) value = minOf(value, values[index - width + 1] + DIAGONAL_DISTANCE)
            }
            values[index] = value
        }
    }
    for (y in height - 1 downTo 0) {
        for (x in width - 1 downTo 0) {
            val index = y * width + x
            var value = values[index]
            if (x + 1 < width) value = minOf(value, values[index + 1] + 1f)
            if (y + 1 < height) {
                value = minOf(value, values[index + width] + 1f)
                if (x > 0) value = minOf(value, values[index + width - 1] + DIAGONAL_DISTANCE)
                if (x + 1 < width) value = minOf(value, values[index + width + 1] + DIAGONAL_DISTANCE)
            }
            values[index] = value
        }
    }
}

internal fun alphaTexture(
    width: Int,
    height: Int,
    coverage: FloatArray,
): ImageBitmap {
    val bitmap = createBitmap(width, height, Bitmap.Config.ALPHA_8)
    val rowBytes = bitmap.rowBytes
    val bytes = ByteArray(rowBytes * height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            bytes[y * rowBytes + x] = (coverage[y * width + x] * 255f).roundToInt().toByte()
        }
    }
    bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
    return bitmap.asImageBitmap()
}
