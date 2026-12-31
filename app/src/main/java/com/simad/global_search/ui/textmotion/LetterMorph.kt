package com.simad.global_search.ui.textmotion

import android.icu.text.BreakIterator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.resolveAsTypeface
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import java.lang.Character.UnicodeScript
import kotlin.math.roundToInt
import android.graphics.Paint as GlyphPaint

internal const val COMPACT_MORPH_DURATION_MILLIS = 180

private val CompactMorphEasing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f)
private const val COMPACT_MOTION_EM = 0.3f
private const val ELLIPSIS = "\u2026"
private const val MAX_INTERRUPTION_PIXELS = 2_000_000L

@Composable
internal fun Modifier.letterMorph(
    from: () -> TextLayoutResult?,
    to: () -> TextLayoutResult?,
    progress: () -> Float,
    interruption: LetterMorphFrame? = null,
    crossfade: Boolean = false,
    onFrame: ((LetterMorphFrame?) -> Unit)? = null,
): Modifier {
    val fontResolver = LocalFontFamilyResolver.current
    val currentFrom by rememberUpdatedState(from)
    val currentTo by rememberUpdatedState(to)
    val currentProgress by rememberUpdatedState(progress)
    val currentInterruption by rememberUpdatedState(interruption)
    val currentOnFrame by rememberUpdatedState(onFrame)
    return this.then(
        remember(fontResolver, crossfade) {
            Modifier.drawWithCache {
                val oldLayout = currentFrom()
                val newLayout = currentTo()
                if (oldLayout == null || newLayout == null || size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawWithContent {
                        drawContent()
                        currentOnFrame?.invoke(null)
                    }
                }
                val previous = currentInterruption?.snapshot
                if (previous == null && oldLayout.hasSameVisibleLayout(newLayout)) {
                    return@drawWithCache onDrawWithContent {
                        drawContent()
                        currentOnFrame?.invoke(null)
                    }
                }
                val drawTransition = when {
                    previous != null -> prepareInterruptedTransition(previous, newLayout)
                    crossfade -> prepareNativeTransition(oldLayout, newLayout)
                    else -> prepareLetterTransition(oldLayout, newLayout, fontResolver)
                }
                onDrawWithContent {
                    val fraction = currentProgress().coerceIn(0f, 1f)
                    if (fraction == 1f) {
                        drawContent()
                        currentOnFrame?.invoke(null)
                    } else {
                        drawTransition(fraction)
                        currentOnFrame?.invoke(
                            LetterMorphFrame(size, Density(density, fontScale), layoutDirection, fraction) {
                                drawTransition(fraction)
                            },
                        )
                    }
                }
            }
        },
    )
}

internal class LetterMorphFrame(
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
    val fraction: Float,
    draw: DrawScope.() -> Unit,
) {
    val snapshot: ImageBitmap? by lazy(LazyThreadSafetyMode.NONE) {
        val width = size.width.roundToInt()
        val height = size.height.roundToInt()
        if (width.toLong() * height > MAX_INTERRUPTION_PIXELS) return@lazy null
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(density, layoutDirection, Canvas(image), size, draw)
        image
    }
}

private fun prepareInterruptedTransition(
    previous: ImageBitmap,
    newLayout: TextLayoutResult,
): DrawScope.(Float) -> Unit {
    val drawTarget = fadingLayout(newLayout)
    return { fraction ->
        clipRect {
            if (fraction < 1f) drawImage(previous, alpha = 1f - fraction)
            drawTarget(fraction)
        }
    }
}

private fun prepareNativeTransition(
    oldLayout: TextLayoutResult,
    newLayout: TextLayoutResult,
): DrawScope.(Float) -> Unit {
    val drawSource = fadingLayout(oldLayout)
    val drawTarget = fadingLayout(newLayout)
    return { fraction ->
        val opacity = fadeProgress(fraction, 0.12f, 0.8f)
        clipRect {
            drawSource(1f - opacity)
            drawTarget(opacity)
        }
    }
}

private fun fadingLayout(layout: TextLayoutResult): DrawScope.(Float) -> Unit {
    val layerPaint = if (layout.layoutInput.text.spanStyles
            .isNotEmpty() || layout.layoutInput.style.brush != null ||
        layout.layoutInput.style.shadow != null ||
        layout.layoutInput.style.background != Color.Unspecified
    ) {
        Paint()
    } else {
        null
    }
    return draw@{ opacity ->
        if (opacity <= 0f) return@draw
        when {
            opacity == 1f -> {
                drawText(layout)
            }

            layerPaint == null -> {
                drawText(layout, alpha = opacity)
            }

            else -> {
                val canvas = drawContext.canvas
                layerPaint.alpha = opacity
                canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
                try {
                    drawText(layout)
                } finally {
                    canvas.restore()
                }
            }
        }
    }
}

private fun CacheDrawScope.prepareLetterTransition(
    oldLayout: TextLayoutResult,
    newLayout: TextLayoutResult,
    fontResolver: FontFamily.Resolver,
): DrawScope.(Float) -> Unit {
    val from = oldLayout.layoutInput.text.text
    val to = newLayout.layoutInput.text.text
    if (oldLayout.layoutInput.style != newLayout.layoutInput.style ||
        !oldLayout.canSplitIntoLetters() || !newLayout.canSplitIntoLetters()
    ) {
        return prepareNativeTransition(oldLayout, newLayout)
    }
    val old = oldLayout.letterFragments(from) ?: return prepareNativeTransition(oldLayout, newLayout)
    val new = newLayout.letterFragments(to) ?: return prepareNativeTransition(oldLayout, newLayout)
    val numbers = numberPositions(from, to, old, new)
    val em = if (newLayout.layoutInput.style.fontSize.isSp) {
        newLayout.layoutInput.style.fontSize
            .toPx()
    } else {
        new.firstOrNull()?.bounds?.height ?: old.firstOrNull()?.bounds?.height ?: 0f
    }
    val glyphMorpher = if (numbers == null) {
        GlyphMorpher(oldLayout, newLayout, this, layoutDirection)
    } else {
        null
    }
    val opticalMatches = if (glyphMorpher != null) {
        val glyphTypeface = fontResolver
            .resolveAsTypeface(
                newLayout.layoutInput.style.fontFamily,
                newLayout.layoutInput.style.fontWeight ?: FontWeight.Normal,
                newLayout.layoutInput.style.fontStyle ?: FontStyle.Normal,
                newLayout.layoutInput.style.fontSynthesis ?: FontSynthesis.All,
            ).value
        val oldPositions = old.map { it.glyphPosition }
        val newPositions = new.map { it.glyphPosition }
        val paint = GlyphPaint().apply { typeface = glyphTypeface }
        val supported = mutableMapOf<String, Boolean>()

        fun hasGlyph(position: GlyphPosition): Boolean = supported.getOrPut(position.canonicalText) {
            position.canonicalText.codePoints().allMatch { paint.hasGlyph(String(Character.toChars(it))) }
        }

        matchOpticalGlyphs(oldPositions, newPositions, em) { before, after, kind, competesWithExact ->
            val source = oldPositions[before]
            val destination = newPositions[after]
            hasGlyph(source) && hasGlyph(destination) &&
                glyphMorpher.accepts(
                    old[before].bounds,
                    new[after].bounds,
                    old[before].baseline,
                    new[after].baseline,
                    kind,
                    source.isShapeReference(destination, kind),
                    competesWithExact,
                    isolateRing = source.usesIsolatedRingWith(destination),
                )
        }
    } else {
        null
    }
    val glyphTweens = opticalMatches?.similar.orEmpty().mapNotNull { match ->
        val source = old[match.pair.old]
        val destination = new[match.pair.new]
        val sourcePosition = source.glyphPosition
        val destinationPosition = destination.glyphPosition
        val tween = glyphMorpher?.prepare(
            source.bounds,
            destination.bounds,
            source.baseline,
            destination.baseline,
            match.kind,
            sourcePosition.isShapeReference(destinationPosition, match.kind),
            isolateRing = sourcePosition.usesIsolatedRingWith(destinationPosition),
        )
        tween?.let { SimilarLetter(match.pair, source.bounds.topLeft, destination.bounds.topLeft, it, match.kind) }
    }
    val (equivalent, similarLetters) = glyphTweens.partition { it.tween.hasEquivalentSilhouette }
    val exact = opticalMatches?.let { it.exact + equivalent.map { letter -> letter.match } } ?: requireNotNull(numbers).matches
    if (glyphMorpher != null && equivalent.isNotEmpty() && exact.size == old.size && old.size == new.size &&
        exact.all { pair ->
            val before = old[pair.old]
            val after = new[pair.new]
            pair.old == pair.new && before.line == after.line &&
                before.bounds == after.bounds && before.baseline == after.baseline &&
                oldLayout.getParagraphDirection(before.offset) == newLayout.getParagraphDirection(after.offset) &&
                oldLayout.getBidiRunDirection(before.offset) == newLayout.getBidiRunDirection(after.offset)
        } && glyphMorpher.hasIdenticalLayout(size.width.roundToInt(), size.height.roundToInt())
    ) {
        return { fraction -> clipRect { drawText(if (fraction < 0.5f) oldLayout else newLayout) } }
    }
    val transition = LetterTransition(old, new, exact, similarLetters, numbers, em)
    val color = newLayout.layoutInput.style.color
        .takeOrElse { Color.Black }
    return { fraction ->
        clipRect {
            when (fraction) {
                0f -> drawText(oldLayout)
                1f -> drawText(newLayout)
                else -> transition.draw(this, oldLayout, newLayout, fraction, color)
            }
        }
    }
}

private fun TextLayoutResult.canSplitIntoLetters(): Boolean {
    if (layoutInput.style.brush != null || layoutInput.style.textDecoration != null ||
        layoutInput.style.shadow != null || layoutInput.style.background != Color.Unspecified ||
        layoutInput.style.fontFeatureSettings != null ||
        layoutInput.text.spanStyles.isNotEmpty() || layoutInput.placeholders.isNotEmpty()
    ) {
        return false
    }
    return layoutInput.text.text.codePoints().allMatch { codePoint ->
        when (UnicodeScript.of(codePoint)) {
            UnicodeScript.LATIN, UnicodeScript.CYRILLIC, UnicodeScript.GREEK, UnicodeScript.COMMON, UnicodeScript.INHERITED -> {
                Character.isBmpCodePoint(codePoint) && Character.getType(codePoint) != Character.FORMAT.toInt()
            }

            else -> {
                false
            }
        }
    }
}

private fun TextLayoutResult.hasSameVisibleLayout(other: TextLayoutResult): Boolean = size == other.size &&
    layoutInput.style == other.layoutInput.style &&
    (layoutInput == other.layoutInput || hasSameVisibleEllipsis(other))

private fun TextLayoutResult.hasSameVisibleEllipsis(other: TextLayoutResult): Boolean {
    if (lineCount == 0 || lineCount != other.lineCount) return false
    val lastLine = lineCount - 1
    if (!isLineEllipsized(lastLine) || !other.isLineEllipsized(lastLine)) return false
    val visibleEnd = getLineEnd(lastLine, visibleEnd = true)
    if (visibleEnd != other.getLineEnd(lastLine, visibleEnd = true)) return false
    if (!layoutInput.text.text.regionMatches(0, other.layoutInput.text.text, 0, visibleEnd)) return false
    return (0..lastLine).all { line ->
        val start = getLineStart(line)
        start == other.getLineStart(line) &&
            getLineEnd(line, visibleEnd = true) == other.getLineEnd(line, visibleEnd = true) &&
            getParagraphDirection(start) == other.getParagraphDirection(start) &&
            getLineLeft(line) == other.getLineLeft(line) &&
            getLineRight(line) == other.getLineRight(line) &&
            getLineTop(line) == other.getLineTop(line) &&
            getLineBottom(line) == other.getLineBottom(line) &&
            getLineBaseline(line) == other.getLineBaseline(line)
    }
}

private data class LetterFragment(
    val text: String,
    val offset: Int,
    val word: Int,
    val line: Int,
    val bounds: Rect,
    val baseline: Float,
) {
    val anchor: Offset get() = Offset(bounds.left, baseline)
    val glyphPosition: GlyphPosition get() = GlyphPosition(text, line, bounds.center.x, baseline, word)
}

private fun TextLayoutResult.letterFragments(
    value: String,
): List<LetterFragment>? {
    val fragments = mutableListOf<LetterFragment>()
    val graphemes = BreakIterator.getCharacterInstance().apply { setText(value) }
    var word = 0
    var wordHasContent = false
    for (line in 0 until lineCount) {
        val lineStart = getLineStart(line)
        val visibleEnd = getLineEnd(line, visibleEnd = true)
        val top = getLineTop(line)
        val bottom = getLineBottom(line)
        val baseline = getLineBaseline(line)
        val lineFragments = mutableListOf<LetterFragment>()
        var start = lineStart
        while (start < visibleEnd) {
            val end = graphemes.following(start)
            if (end == BreakIterator.DONE || end > visibleEnd) break
            val grapheme = value.substring(start, end)
            if (grapheme.all(Char::isWhitespace)) {
                if (wordHasContent) word++
                wordHasContent = false
            } else {
                val box = getBoundingBox(start)
                var left = box.left
                var right = box.right
                for (offset in start + 1 until end) {
                    val continuation = getBoundingBox(offset)
                    left = minOf(left, continuation.left)
                    right = maxOf(right, continuation.right)
                }
                if (right > left) {
                    lineFragments += LetterFragment(grapheme, start, word, line, Rect(left, top, right, bottom), baseline)
                } else {
                    return null
                }
                wordHasContent = true
            }
            start = end
        }
        if (isLineEllipsized(line)) {
            val rtl = getParagraphDirection(lineStart) == ResolvedTextDirection.Rtl
            val left = if (rtl) getLineLeft(line) else lineFragments.maxOfOrNull { it.bounds.right } ?: getLineLeft(line)
            val right = if (rtl) lineFragments.minOfOrNull { it.bounds.left } ?: getLineRight(line) else getLineRight(line)
            if (right > left) {
                lineFragments += LetterFragment(ELLIPSIS, visibleEnd, word, line, Rect(left, top, right, bottom), baseline)
            }
        }
        fragments += lineFragments
        if (getLineEnd(line) > visibleEnd && !isLineEllipsized(line)) {
            if (wordHasContent) word++
            wordHasContent = false
        }
    }
    return fragments
}

private data class MovingLetter(
    val fragment: LetterFragment,
    val delta: Offset,
    val rollDistance: Float = 0f,
    val visibility: List<GlyphVisibility> = emptyList(),
) {
    fun opacityAt(
        motion: Float,
        base: Float,
    ): Float = if (visibility.isEmpty()) base else base * visibility.minOf { it.at(motion) }
}

private data class SharedLetter(
    val destination: LetterFragment,
    val delta: Offset,
)

private data class SimilarLetter(
    val match: LetterMatch,
    val start: Offset,
    val end: Offset,
    val tween: GlyphTween,
    val kind: OpticalPairKind,
)

private data class NumberPositions(
    val matches: List<LetterMatch>,
    val oldDigits: Map<Int, Offset>,
    val newDigits: Map<Int, Offset>,
)

private val AmountLabel = Regex("""[\p{Sc}+\-\s\p{Zs}]*\p{Nd}+(?:[\s\p{Zs}.,]\p{Nd}+)*[\p{Sc}%\s\p{Zs}]*""")

private fun amountPlaces(value: String): Map<Int, Int>? {
    if (!AmountLabel.matches(value)) return null
    val digits = value.indices.filter { value[it].isDigit() }
    val decimal = maxOf(value.lastIndexOf(','), value.lastIndexOf('.'))
    val integerCount = if (decimal < 0) digits.size else digits.count { it < decimal }
    return digits.mapIndexed { index, offset -> offset to integerCount - index - 1 }.toMap()
}

private fun numberPositions(
    from: String,
    to: String,
    old: List<LetterFragment>,
    new: List<LetterFragment>,
): NumberPositions? {
    val oldPlaces = amountPlaces(from) ?: return null
    val newPlaces = amountPlaces(to) ?: return null
    val oldByPlace = old.filter { it.offset in oldPlaces }.associateBy { oldPlaces.getValue(it.offset) }
    val newByPlace = new.filter { it.offset in newPlaces }.associateBy { newPlaces.getValue(it.offset) }
    val oldKeys = old.map { it.text to oldPlaces[it.offset] }
    val newKeys = new.map { it.text to newPlaces[it.offset] }
    return NumberPositions(
        matches = occurrenceMatches(oldKeys, newKeys),
        oldDigits = oldPlaces.mapValues { (_, place) ->
            val before = oldByPlace[place]
            val after = newByPlace[place]
            if (before != null && after != null) after.anchor - before.anchor else Offset.Zero
        },
        newDigits = newPlaces.mapValues { (_, place) ->
            val before = oldByPlace[place]
            val after = newByPlace[place]
            if (before != null && after != null) before.anchor - after.anchor else Offset.Zero
        },
    )
}

private class LetterTransition(
    old: List<LetterFragment>,
    new: List<LetterFragment>,
    pairs: List<LetterMatch>,
    private val similar: List<SimilarLetter>,
    numbers: NumberPositions?,
    em: Float,
) {
    private val compactLimit = em * COMPACT_MOTION_EM
    private val shared = pairs.map {
        val source = old[it.old]
        val destination = new[it.new]
        val delta = source.anchor - destination.anchor
        SharedLetter(destination, delta)
    }
    private val matched = pairs + similar.map { it.match }
    private val resizingInk = similar.mapNotNull { letter ->
        if (letter.kind != OpticalPairKind.Silhouette || !letter.tween.changesInkHeight) return@mapNotNull null
        letter.tween.inkBounds(letter.start, 0f) to letter.tween.inkBounds(letter.end, 1f)
    }
    private val outgoing = unmatchedLetters(
        old,
        matched.associate { it.old to new[it.new].anchor - old[it.old].anchor },
        numbers?.oldDigits,
        fadesOut = true,
    )
    private val incoming = unmatchedLetters(
        new,
        matched.associate { it.new to old[it.old].anchor - new[it.new].anchor },
        numbers?.newDigits,
        fadesOut = false,
    )

    private fun unmatchedLetters(
        fragments: List<LetterFragment>,
        anchors: Map<Int, Offset>,
        numberDeltas: Map<Int, Offset>?,
        fadesOut: Boolean,
    ): List<MovingLetter> = fragments.mapIndexedNotNull { index, fragment ->
        if (index in anchors) return@mapIndexedNotNull null
        val numberDelta = numberDeltas?.get(fragment.offset)
        val delta = numberDelta ?: run {
            val earlier = anchors.keys.filter { it < index }.maxOrNull()
            val later = anchors.keys.filter { it > index }.minOrNull()
            val nearest = (if (fadesOut) later ?: earlier else earlier ?: later)
            anchors[nearest] ?: Offset.Zero
        }
        val rollDistance = if (numberDelta == null) 0f else fragment.bounds.height
        val x = delta.x.coerceIn(-compactLimit, compactLimit)
        val y = if (rollDistance > 0f) 0f else delta.y.coerceIn(-compactLimit, compactLimit)
        val movement = Offset(x, y)
        MovingLetter(
            fragment,
            movement,
            rollDistance.coerceAtMost(compactLimit),
            visibility = glyphVisibility(fragment.bounds, movement, fadesOut),
        )
    }

    private fun glyphVisibility(
        bounds: Rect,
        movement: Offset,
        fadesOut: Boolean,
    ): List<GlyphVisibility> {
        if (resizingInk.isEmpty()) return emptyList()
        val start = if (fadesOut) Offset.Zero else movement
        val end = if (fadesOut) movement else Offset.Zero
        return resizingInk.mapNotNull { (startInk, endInk) ->
            GlyphVisibility.duringResize(bounds, startInk.translate(-start), endInk.translate(-end), fadesOut)
        }
    }

    fun draw(
        scope: DrawScope,
        oldLayout: TextLayoutResult,
        newLayout: TextLayoutResult,
        fraction: Float,
        color: Color,
    ) = with(scope) {
        val motion = CompactMorphEasing.transform(fraction)
        val opacityIn = fadeProgress(fraction, 0.12f, 0.8f)
        val opacityOut = 1f - opacityIn
        val minScale = 0.98f
        for (letter in outgoing) {
            if (letter.rollDistance > 0f) {
                drawRollingDigit(oldLayout, letter, motion, motion, opacityOut)
            } else {
                val delta = letter.delta * motion
                val alpha = letter.opacityAt(motion, opacityOut)
                drawLetter(oldLayout, letter.fragment, delta, lerp(1f, minScale, motion), alpha)
            }
        }
        for (letter in incoming) {
            if (letter.rollDistance > 0f) {
                drawRollingDigit(newLayout, letter, 1f - motion, motion - 1f, opacityIn)
            } else {
                val delta = letter.delta * (1f - motion)
                val alpha = letter.opacityAt(motion, opacityIn)
                drawLetter(newLayout, letter.fragment, delta, lerp(minScale, 1f, motion), alpha)
            }
        }
        for (letter in similar) {
            letter.tween.draw(this, motion, lerp(letter.start, letter.end, motion), color)
        }
        for (letter in shared) {
            drawLetter(newLayout, letter.destination, letter.delta * (1f - motion), 1f, 1f)
        }
    }
}

private fun fadeProgress(
    fraction: Float,
    start: Float,
    end: Float,
): Float = ((fraction - start) / (end - start)).coerceIn(0f, 1f)

private fun DrawScope.drawRollingDigit(
    layout: TextLayoutResult,
    letter: MovingLetter,
    position: Float,
    roll: Float,
    opacity: Float,
) {
    if (opacity <= 0f) return
    val delta = lerp(Offset.Zero, letter.delta, position)
    translate(delta.x, delta.y) {
        clipRect(letter.fragment.bounds.left, letter.fragment.bounds.top, letter.fragment.bounds.right, letter.fragment.bounds.bottom) {
            translate(top = letter.rollDistance * roll) {
                clipRect(letter.fragment.bounds.left, letter.fragment.bounds.top, letter.fragment.bounds.right, letter.fragment.bounds.bottom) {
                    drawText(layout, alpha = opacity)
                }
            }
        }
    }
}

private fun DrawScope.drawLetter(
    layout: TextLayoutResult,
    letter: LetterFragment,
    delta: Offset,
    scale: Float,
    opacity: Float,
) {
    if (opacity <= 0f) return
    translate(delta.x, delta.y) {
        scale(scale, scale, pivot = letter.bounds.center) {
            clipRect(letter.bounds.left, letter.bounds.top, letter.bounds.right, letter.bounds.bottom) {
                drawText(layout, alpha = opacity)
            }
        }
    }
}
