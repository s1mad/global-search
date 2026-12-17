package com.simad.global_search.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.textmotion.COMPACT_MORPH_DURATION_MILLIS
import com.simad.global_search.ui.textmotion.LetterMorphFrame
import com.simad.global_search.ui.textmotion.letterMorph
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.animationsEnabled

internal data class AnimatedTextSpec(
    val text: String,
    val modifier: Modifier,
    val style: TextStyle,
    val color: Color,
    val fontWeight: FontWeight?,
    val textAlign: TextAlign?,
    val softWrap: Boolean,
    val maxLines: Int,
    val overflow: TextOverflow,
    val minLines: Int,
    val onTextLayout: ((TextLayoutResult) -> Unit)?,
    val autoSize: TextAutoSize?,
)

internal val LocalAnimatedText = staticCompositionLocalOf<(@Composable (AnimatedTextSpec) -> Unit)?> { null }

@Composable
internal fun AnimatedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
    crossfadeKey: Any? = null,
) {
    val renderer = LocalAnimatedText.current
    if (renderer != null) {
        renderer(
            AnimatedTextSpec(
                text = text,
                modifier = modifier,
                style = style.merge(
                    fontSize = fontSize,
                    fontStyle = fontStyle,
                    fontFamily = fontFamily,
                    letterSpacing = letterSpacing,
                    textDecoration = textDecoration,
                    lineHeight = lineHeight,
                ),
                color = color,
                fontWeight = fontWeight,
                textAlign = textAlign,
                softWrap = softWrap,
                maxLines = maxLines,
                overflow = overflow,
                minLines = minLines,
                onTextLayout = onTextLayout,
                autoSize = autoSize,
            ),
        )
        return
    }

    val paintStyle = style.merge(
        color = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } },
        textDecoration = textDecoration,
    )
    AnimatedTextPresentation(text, modifier, overflow, paintStyle, onTextLayout, crossfadeKey) { presentation, captureLayout ->
        Text(
            text = text,
            modifier = presentation,
            color = color,
            autoSize = autoSize,
            fontSize = fontSize,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            letterSpacing = letterSpacing,
            textDecoration = textDecoration,
            textAlign = textAlign,
            lineHeight = lineHeight,
            overflow = overflow,
            softWrap = softWrap,
            maxLines = maxLines,
            minLines = minLines,
            onTextLayout = captureLayout,
            style = style,
        )
    }
}

@Composable
internal fun AnimatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    roundedHighlight: Pair<SpanStyle, Color>? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
    crossfadeKey: Any? = null,
) {
    val drawOverText = inlineContent.isEmpty() && !text.hasLinkAnnotations(0, text.length)
    val paintStyle = style.merge(
        color = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } },
        textDecoration = textDecoration,
    )
    AnimatedTextPresentation(text.text, modifier, overflow, paintStyle, onTextLayout, crossfadeKey, drawOverText, roundedHighlight) { presentation, captureLayout ->
        Text(
            text = text,
            modifier = presentation,
            color = color,
            autoSize = autoSize,
            fontSize = fontSize,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            letterSpacing = letterSpacing,
            textDecoration = textDecoration,
            textAlign = textAlign,
            lineHeight = lineHeight,
            overflow = overflow,
            softWrap = softWrap,
            maxLines = maxLines,
            minLines = minLines,
            inlineContent = inlineContent,
            onTextLayout = captureLayout,
            style = style,
        )
    }
}

@Composable
private fun AnimatedTextPresentation(
    text: String,
    modifier: Modifier,
    overflow: TextOverflow,
    paintStyle: TextStyle,
    onTextLayout: ((TextLayoutResult) -> Unit)?,
    crossfadeKey: Any?,
    drawOverText: Boolean = true,
    roundedHighlight: Pair<SpanStyle, Color>? = null,
    content: @Composable (Modifier, (TextLayoutResult) -> Unit) -> Unit,
) {
    if (!drawOverText) {
        content(modifier, { onTextLayout?.invoke(it) })
        return
    }

    val rendered = remember { RenderedText() }
    val captureLayout: (TextLayoutResult) -> Unit = remember(rendered, onTextLayout) {
        { native ->
            rendered.layout = RenderedLayout(native, tightEllipsisLayout(native))
            onTextLayout?.invoke(native)
        }
    }
    val motion = remember(text) {
        Snapshot.withoutReadObservation { rendered.motionTo(text, crossfadeKey) }
    }
    SideEffect {
        rendered.text = text
        rendered.motion = motion
        rendered.crossfadeKey = crossfadeKey
    }

    val painting = if (overflow != TextOverflow.Ellipsis) {
        Modifier
    } else {
        Modifier.drawWithContent {
            val layout = rendered.layout
            if (layout != null && layout.fitted !== layout.native) {
                val brush = paintStyle.brush
                val shadow = paintStyle.shadow ?: Shadow.None
                val decoration = paintStyle.textDecoration ?: TextDecoration.None
                val style = paintStyle.drawStyle ?: Fill
                if (brush == null) {
                    drawText(layout.fitted, color = paintStyle.color, shadow = shadow, textDecoration = decoration, drawStyle = style)
                } else {
                    drawText(layout.fitted, brush, alpha = paintStyle.alpha, shadow = shadow, textDecoration = decoration, drawStyle = style)
                }
            } else {
                drawContent()
            }
        }
    }
    val highlightDrawing = if (roundedHighlight == null) {
        Modifier
    } else {
        Modifier.drawWithCache {
            val layout = rendered.layout?.fitted
            val boxes = layout
                ?.let {
                    it.layoutInput.text.spanStyles
                        .filter { span -> span.item == roundedHighlight.first }
                        .flatMap { span ->
                            (span.start until span.end.coerceAtMost(it.layoutInput.text.length)).map(it::getBoundingBox)
                        }.filter { box -> box.width > 0f && box.height > 0f }
                }.orEmpty()
            val merged = mergeHighlightBoxes(boxes)
            val radius = CornerRadius(AppDimensions.SearchMatchCorner.toPx())
            onDrawWithContent {
                clipRect {
                    merged.forEach { box ->
                        drawRoundRect(
                            color = roundedHighlight.second,
                            topLeft = Offset(box.left, box.top),
                            size = Size(box.width, box.height),
                            cornerRadius = radius,
                        )
                    }
                }
                drawContent()
            }
        }
    }
    content(modifier.then(highlightDrawing).animateTextMorph(motion, rendered).then(painting), captureLayout)
}

internal fun mergeHighlightBoxes(boxes: List<Rect>): List<Rect> {
    val merged = mutableListOf<Rect>()
    boxes.sortedWith(compareBy({ it.top }, { it.left })).forEach { box ->
        val previous = merged.lastOrNull()
        if (previous != null && previous.top == box.top && previous.bottom == box.bottom && box.left <= previous.right + 0.5f) {
            merged[merged.lastIndex] = Rect(previous.left, previous.top, maxOf(previous.right, box.right), previous.bottom)
        } else {
            merged.add(box)
        }
    }
    return merged
}

@Composable
private fun Modifier.animateTextMorph(
    motion: TextMotion?,
    rendered: RenderedText,
): Modifier {
    if (motion?.source == null) return this
    if (!animationsEnabled(AnimationType.TEXT) || rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
        SideEffect { motion.finish() }
        return this
    }
    LaunchedEffect(motion) {
        motion.progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = COMPACT_MORPH_DURATION_MILLIS, easing = LinearEasing),
        )
        motion.finish()
    }
    return letterMorph(
        from = { motion.source },
        to = { rendered.layout?.fitted },
        progress = { motion.progress.value },
        interruption = motion.interruption,
        crossfade = motion.crossfade,
        onFrame = { motion.lastFrame = it },
    )
}

private class RenderedText {
    var text: String? = null
    var motion: TextMotion? = null
    var crossfadeKey: Any? = null
    var layout by mutableStateOf<RenderedLayout?>(null)

    fun motionTo(
        target: String,
        key: Any?,
    ): TextMotion? {
        if (text == null || text == target) return null
        val active = motion
        val frame = active?.lastFrame
        val crossfade = key != null && crossfadeKey != null && key != crossfadeKey
        val source = active?.source
        if (active != null && source != null && (frame?.fraction ?: active.progress.value) == 0f) {
            return if (crossfade && !active.crossfade) TextMotion(source, null, crossfade = true) else active
        }
        return layout?.fitted?.let { TextMotion(it, frame, crossfade) }
    }
}

private data class RenderedLayout(
    val native: TextLayoutResult,
    val fitted: TextLayoutResult,
)

private class TextMotion(
    source: TextLayoutResult,
    var interruption: LetterMorphFrame?,
    val crossfade: Boolean,
) {
    var source by mutableStateOf<TextLayoutResult?>(source)
    var lastFrame: LetterMorphFrame? = null
    val progress = Animatable(0f)

    fun finish() {
        source = null
        interruption = null
        lastFrame = null
    }
}
