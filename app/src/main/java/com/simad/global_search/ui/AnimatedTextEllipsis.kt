package com.simad.global_search.ui

import android.icu.text.BreakIterator
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import java.util.Locale

internal fun tightEllipsisLayout(native: TextLayoutResult): TextLayoutResult {
    if (native.layoutInput.overflow != TextOverflow.Ellipsis || (0 until native.lineCount).none(native::isLineEllipsized)) return native

    val full = native.layoutInput.text
    val measurer = TextMeasurer(
        native.layoutInput.fontFamilyResolver,
        native.layoutInput.defaultLocaleList,
        native.layoutInput.density,
        native.layoutInput.layoutDirection,
        cacheSize = 0,
    )
    val breaks = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(full.text) }
    val constraints = native.layoutInput.constraints.copy(minWidth = native.size.width, maxWidth = native.size.width)

    fun measure(text: AnnotatedString) = measurer.measure(
        text = text,
        style = native.layoutInput.style,
        overflow = TextOverflow.Ellipsis,
        softWrap = native.layoutInput.softWrap,
        maxLines = native.lineCount,
        constraints = constraints,
        density = native.layoutInput.density,
        layoutDirection = native.layoutInput.layoutDirection,
        fontFamilyResolver = native.layoutInput.fontFamilyResolver,
        skipCache = true,
    )

    fun candidate(offset: Int): TextLayoutResult {
        var end = if (breaks.isBoundary(offset)) offset else breaks.preceding(offset)
        while (end > 0) {
            val start = breaks.preceding(end)
            if (!full.text.trimsBeforeEllipsis(start, end)) break
            end = start
        }
        return measure(
            buildAnnotatedString {
                append(full.subSequence(0, end))
                append('…')
                full.spanStyles.forEach { span ->
                    if (span.start < end && end < span.end) addStyle(span.item, end, end + 1)
                }
            },
        )
    }

    fun fits(layout: TextLayoutResult) = !layout.didOverflowWidth && (0 until layout.lineCount).none(layout::isLineEllipsized)

    var best = candidate(0)
    if (!fits(best)) return measure(AnnotatedString(""))
    if (full.length < 2) return best
    var low = 1
    var high = full.length - 1
    var probe = native.getLineEnd(native.lineCount - 1, visibleEnd = true).coerceIn(low, high)
    var stride = 1L
    var foundUpperBound = false
    while (low <= high) {
        val layout = candidate(probe)
        if (fits(layout)) {
            best = layout
            low = probe + 1
        } else {
            high = probe - 1
            foundUpperBound = true
        }
        probe = if (foundUpperBound) {
            low + (high - low) / 2
        } else {
            val next = minOf(probe + stride, high.toLong()).toInt()
            stride *= 2
            next
        }
    }
    return best
}

private fun String.trimsBeforeEllipsis(
    start: Int,
    end: Int,
): Boolean {
    val first = codePointAt(start)
    if (this[end - 1] == '\u20E3') return false
    return when (first) {
        '"'.code, '\''.code -> start == 0 || this[start - 1].isWhitespace()

        '%'.code, '‰'.code, '‱'.code, '٪'.code -> false

        else -> when (Character.getType(first).toByte()) {
            Character.START_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION,
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.OTHER_PUNCTUATION,
            Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
            Character.FORMAT, Character.CONTROL, Character.MATH_SYMBOL,
            -> true

            else -> false
        }
    }
}
