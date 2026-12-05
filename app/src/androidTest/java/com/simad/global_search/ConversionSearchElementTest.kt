package com.simad.global_search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simad.global_search.feature.search.ui.elements.ConversionCellDisplay
import com.simad.global_search.feature.search.ui.elements.ConversionSearchElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ConversionSearchElementTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun longNumbersFitOnOneLineInTheStackedLayoutAndScaleInRtl() {
        val input = "-1 234 567 890 123.45"
        val output = "-987 654 312 098 765.43"
        var shortAmounts by mutableStateOf(true)
        var fontScale by mutableStateOf(1f)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                MaterialTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        ConversionSearchElement(
                            from = cell(if (shortAmounts) "12" else input, "USD"),
                            to = cell(if (shortAmounts) "98" else output, "EUR"),
                            status = null,
                            selected = false,
                            swapDescription = "Swap currencies",
                            onSwap = {},
                        )
                    }
                }
            }
        }

        fun bounds(unit: String) = compose.onNodeWithContentDescription("Copy $unit").fetchSemanticsNode().boundsInRoot

        assertEquals(bounds("USD").center.y, bounds("EUR").center.y, 1f)
        val horizontalSwap = compose.onNodeWithContentDescription("Swap currencies").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { shortAmounts = false }
        val from = bounds("USD")
        val to = bounds("EUR")
        val verticalSwap = compose.onNodeWithContentDescription("Swap currencies").fetchSemanticsNode().boundsInRoot
        assertTrue(from.bottom < to.top)
        assertEquals(from.width, to.width, 1f)
        assertEquals(horizontalSwap.center.x, verticalSwap.center.x, 1f)
        assertEquals((from.bottom + to.top) / 2f, verticalSwap.center.y, 1f)

        val defaultDigitWidth = visibleLayout(output).getBoundingBox(1).width
        visibleLayout(input)
        compose.runOnIdle {
            fontScale = 2f
            direction = LayoutDirection.Rtl
        }
        val largeDigitWidth = visibleLayout(output).getBoundingBox(1).width
        visibleLayout(input)
        assertTrue(
            "Expected larger digits, got $defaultDigitWidth px and $largeDigitWidth px",
            largeDigitWidth > defaultDigitWidth,
        )
    }

    private fun visibleLayout(amount: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText(amount, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().also {
            assertEquals(1, it.lineCount)
            assertFalse(it.hasVisualOverflow)
            assertEquals(amount.length, it.getLineEnd(it.lineCount - 1))
        }
    }

    private fun cell(
        amount: String,
        unit: String,
    ) = ConversionCellDisplay(
        amount = amount,
        unit = unit,
        unitName = unit,
        unitDescription = unit,
        copyDescription = "Copy $unit",
        copySequence = null,
        onChoose = {},
        onCopy = {},
    )
}
