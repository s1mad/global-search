package com.simad.global_search

import android.icu.text.BreakIterator
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.simad.global_search.ui.tightEllipsisLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
class AnimatedTextEllipsisTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun truncationUsesTheAvailableWidthAndKeepsWholeGraphemes() {
        compose.setContent {
            val measurer = rememberTextMeasurer()
            SideEffect {
                val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp)

                fun fit(
                    text: AnnotatedString,
                    width: Int,
                    lines: Int = 1,
                    direction: LayoutDirection = LayoutDirection.Ltr,
                ) = tightEllipsisLayout(
                    native = measurer.measure(
                        text = text,
                        constraints = Constraints(maxWidth = width),
                        maxLines = lines,
                        style = style,
                        layoutDirection = direction,
                        overflow = TextOverflow.Ellipsis,
                    ),
                )

                fun width(text: String) = measurer.measure(text, style = style).size.width

                for ((prefix, expected) in listOf(
                    "текст, " to "текст…",
                    "текст..." to "текст…",
                    "текст… " to "текст…",
                    "путь / " to "путь…",
                    "часть (" to "часть…",
                    "слово \"" to "слово…",
                    "«текст»" to "«текст»…",
                    "(этап 2)" to "(этап 2)…",
                    "готово 50%" to "готово 50%…",
                    "ключ #️⃣" to "ключ #️⃣…",
                )) {
                    val full = AnnotatedString(prefix + "продолжение")
                    assertEquals(prefix, expected, fit(full, width(prefix + "…")).layoutInput.text.text)
                }

                val marked = buildAnnotatedString {
                    append("one longword")
                    addStyle(SpanStyle(background = Color.Red), 4, length)
                }
                assertEquals("one…", fit(marked, width("one …")).layoutInput.text.text)
                val insideWord = fit(marked, width("one lon…")).layoutInput.text
                assertEquals("one lon…", insideWord.text)
                assertTrue(insideWord.spanStyles.any { it.item.background == Color.Red && it.end == insideWord.length })
                assertEquals("one\nlong…", fit(AnnotatedString("one\nlongword"), width("long…"), 2).layoutInput.text.text)

                for ((value, direction) in listOf("Ae\u0301e\u0301 wordword" to LayoutDirection.Ltr, "שלום עולם ארוך" to LayoutDirection.Rtl)) {
                    val breaks = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(value) }
                    for (maxWidth in 1..width(value) step 3) {
                        val output = fit(AnnotatedString(value), maxWidth, direction = direction).layoutInput.text.text
                        if (output.isEmpty() || output == value) continue
                        assertTrue(output.endsWith('…'))
                        val prefix = output.dropLast(1)
                        assertTrue(value.startsWith(prefix) && breaks.isBoundary(prefix.length))
                        assertTrue(prefix.lastOrNull()?.isWhitespace() != true)
                    }
                }
                assertEquals("", fit(AnnotatedString("wide title"), 1).layoutInput.text.text)
                val short = measurer.measure("Fits", style = style, overflow = TextOverflow.Ellipsis)
                assertSame(short, tightEllipsisLayout(short))
            }
        }
        compose.waitForIdle()
    }
}
