package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.roundToInt

private const val LANDMARK_TOLERANCE = 0.13f
private const val CONTOUR_TOLERANCE = 0.012f
private const val SEGMENT_POINTS = 10

private val WideLandmarks = listOf(
    Offset(0.17f, 0f),
    Offset(0.29f, 0.70f),
    Offset(0.44f, 0f),
    Offset(0.56f, 0f),
    Offset(0.71f, 0.70f),
    Offset(0.83f, 0f),
    Offset(1f, 0f),
    Offset(0.79f, 1f),
    Offset(0.66f, 1f),
    Offset(0.50f, 0.30f),
    Offset(0.34f, 1f),
    Offset(0.21f, 1f),
)

private val NarrowLandmarks = listOf(
    Offset(0.24f, 0f),
    Offset(0.44f, 0.53f),
    Offset(0.50f, 0.72f),
    Offset(0.50f, 0.72f),
    Offset(0.56f, 0.53f),
    Offset(0.76f, 0f),
    Offset(1f, 0f),
    Offset(0.61f, 1f),
    Offset(0.55f, 1f),
    Offset(0.50f, 1f),
    Offset(0.45f, 1f),
    Offset(0.39f, 1f),
)

internal class GlyphFold(
    private val source: List<Offset>,
    private val destination: List<Offset>,
) {
    private val path = Path()

    fun draw(
        scope: DrawScope,
        motion: Float,
        color: Color,
        sourceIsWide: Boolean,
    ) = with(scope) {
        val progress = if (sourceIsWide) motion else 1f - motion
        path.rewind()
        val start = lerp(source.first(), destination.first(), progress)
        path.moveTo(start.x, start.y)
        for (index in 1 until source.size) {
            val point = lerp(source[index], destination[index], progress)
            path.lineTo(point.x, point.y)
        }
        path.close()
        drawPath(path, color)
    }
}

internal fun prepareGlyphFold(
    wide: FloatArray,
    narrow: FloatArray,
    width: Int,
    height: Int,
    border: Int,
): GlyphFold? {
    if (!supportsGlyphFold(wide, narrow, width, height)) return null
    val wideContour = traceGlyphContour(wide, width, height) ?: return null
    val narrowContour = traceGlyphContour(narrow, width, height) ?: return null
    val widePoints = matchLandmarks(wideContour, WideLandmarks, width, height, border) ?: return null
    val narrowPoints = matchLandmarks(narrowContour, NarrowLandmarks, width, height, border) ?: return null
    return GlyphFold(widePoints, narrowPoints)
}

private fun supportsGlyphFold(
    wide: FloatArray,
    narrow: FloatArray,
    width: Int,
    height: Int,
): Boolean {
    val upper = (height * 0.17f).roundToInt()
    val lower = (height * 0.58f).roundToInt()
    var wideArms = 0
    var narrowArms = 0
    for (row in upper..lower) {
        if (countInkRuns(wide, width, row) in 3..4) wideArms++
        if (countInkRuns(narrow, width, row) == 2) narrowArms++
    }
    return wideArms >= (lower - upper + 1) / 2 && narrowArms >= (lower - upper + 1) / 2
}

private fun countInkRuns(
    coverage: FloatArray,
    width: Int,
    row: Int,
): Int {
    var count = 0
    var inInk = false
    for (x in 0 until width) {
        val ink = coverage[row * width + x] >= 0.5f
        if (ink && !inInk) count++
        inInk = ink
    }
    return count
}

private fun traceGlyphContour(
    coverage: FloatArray,
    width: Int,
    height: Int,
): List<Offset>? {
    val first = IntArray(coverage.size * 2) { -1 }
    val second = IntArray(first.size) { -1 }
    var edgeCount = 0

    fun connect(
        from: Int,
        to: Int,
    ) {
        if (first[from] == -1) first[from] = to else second[from] = to
    }

    val crossing = IntArray(4)
    for (y in 0 until height - 1) {
        for (x in 0 until width - 1) {
            val origin = y * width + x
            val topLeft = coverage[origin] >= 0.5f
            val topRight = coverage[origin + 1] >= 0.5f
            val bottomLeft = coverage[origin + width] >= 0.5f
            val bottomRight = coverage[origin + width + 1] >= 0.5f
            var count = 0
            if (topLeft != topRight) crossing[count++] = origin * 2
            if (topRight != bottomRight) crossing[count++] = (origin + 1) * 2 + 1
            if (bottomLeft != bottomRight) crossing[count++] = (origin + width) * 2
            if (topLeft != bottomLeft) crossing[count++] = origin * 2 + 1
            if (count == 4) return null
            if (count == 2) {
                val from = crossing[0]
                val to = crossing[1]
                connect(from, to)
                connect(to, from)
                edgeCount++
            }
        }
    }

    val start = first.indexOfFirst { it >= 0 }
    if (start < 0) return null
    val outline = ArrayList<Offset>(edgeCount)
    var previous = -1
    var edge = start
    do {
        if (first[edge] < 0 || second[edge] < 0 || outline.size >= edgeCount) return null
        val origin = edge / 2
        val vertical = edge % 2 == 1
        val next = origin + if (vertical) width else 1
        val ratio = (0.5f - coverage[origin]) / (coverage[next] - coverage[origin])
        val x = origin % width + 0.5f
        val y = origin / width + 0.5f
        outline.add(if (vertical) Offset(x, y + ratio) else Offset(x + ratio, y))
        val nextEdge = if (first[edge] == previous) second[edge] else first[edge]
        previous = edge
        edge = nextEdge
    } while (edge != start)
    if (outline.size != edgeCount) return null

    var area = 0f
    for (index in outline.indices) {
        val a = outline[index]
        val b = outline[(index + 1) % outline.size]
        area += a.x * b.y - a.y * b.x
    }
    if (area < 0f) outline.reverse()
    val leftTip = outline.indices.minBy { outline[it].x / width + outline[it].y / height }
    return List(outline.size + 1) { outline[(leftTip + it) % outline.size] }
}

private fun matchLandmarks(
    contour: List<Offset>,
    landmarks: List<Offset>,
    width: Int,
    height: Int,
    border: Int,
): List<Offset>? {
    val contentWidth = width - 2 * border
    val contentHeight = height - 2 * border
    val normalized = contour.map { Offset((it.x - border) / contentWidth, (it.y - border) / contentHeight) }
    val landmarkIndices = IntArray(landmarks.size + 2)
    landmarkIndices[landmarkIndices.lastIndex] = contour.lastIndex
    var from = 0
    for ((index, landmark) in landmarks.withIndex()) {
        val next = (from until contour.lastIndex).minByOrNull { (landmark - normalized[it]).getDistanceSquared() } ?: return null
        if ((landmark - normalized[next]).getDistanceSquared() > LANDMARK_TOLERANCE * LANDMARK_TOLERANCE) return null
        landmarkIndices[index + 1] = next
        from = next
    }

    val tolerance = CONTOUR_TOLERANCE * maxOf(contentWidth, contentHeight)
    return buildList {
        add(contour.first())
        for (index in 1 until landmarkIndices.size) {
            val first = landmarkIndices[index - 1]
            val last = landmarkIndices[index]
            val segment = contour.subList(first, last + 1)
            val simplified = buildList {
                add(segment.first())
                appendSimplified(segment, 0, segment.lastIndex, tolerance)
            }
            appendSamples(simplified)
        }
    }
}

private fun MutableList<Offset>.appendSimplified(
    points: List<Offset>,
    first: Int,
    last: Int,
    tolerance: Float,
) {
    val start = points[first]
    val end = points[last]
    val delta = end - start
    val squaredLength = delta.getDistanceSquared()
    var split = -1
    var farthest = tolerance * tolerance
    for (index in first + 1 until last) {
        val offset = points[index] - start
        val ratio = if (squaredLength > 0f) ((offset.x * delta.x + offset.y * delta.y) / squaredLength).coerceIn(0f, 1f) else 0f
        val distance = (points[index] - lerp(start, end, ratio)).getDistanceSquared()
        if (distance > farthest) {
            split = index
            farthest = distance
        }
    }
    if (split < 0) {
        add(end)
    } else {
        appendSimplified(points, first, split, tolerance)
        appendSimplified(points, split, last, tolerance)
    }
}

private fun MutableList<Offset>.appendSamples(points: List<Offset>) {
    val lengths = FloatArray(points.size)
    for (index in 1 until points.size) {
        lengths[index] = lengths[index - 1] + (points[index] - points[index - 1]).getDistance()
    }
    var edge = 1
    for (index in 1..SEGMENT_POINTS) {
        val distance = lengths.last() * index / SEGMENT_POINTS
        while (edge < lengths.lastIndex && distance > lengths[edge]) edge++
        val length = lengths[edge] - lengths[edge - 1]
        val progress = if (length > 0f) (distance - lengths[edge - 1]) / length else 0f
        add(lerp(points[edge - 1], points[edge], progress))
    }
}
