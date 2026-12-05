package com.simad.global_search

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.feature.search.presentation.normalizeCalculation
import com.simad.global_search.feature.search.ui.input.applyEdit
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculationDraftInputTest {
    @Test
    fun removesEmptyLinesAndIndentationButKeepsNumberGroupingAndSelection() {
        val original = "  100 000 / 2\r\n   \n  1,5 + 2\n\n"
        val selection = TextRange(start = original.indexOf("1,5"), end = original.length)
        val input = TextFieldValue(
            text = original,
            selection = selection,
        )
        val value = input.applyEdit(normalizeCalculation(input.text))
        assertEquals("100 000 / 2\n1,5 + 2\n", value.text)
        assertEquals(
            TextRange(start = value.text.indexOf("1,5"), end = value.text.length),
            value.selection,
        )
    }

    @Test
    fun anEmptyExpressionCannotStartWithAWhitespaceOnlyLine() {
        val input = TextFieldValue(
            text = "  \n\n\t",
            selection = TextRange(5),
        )
        val value = input.applyEdit(normalizeCalculation(input.text))
        assertEquals(TextFieldValue(), value)
    }
}
