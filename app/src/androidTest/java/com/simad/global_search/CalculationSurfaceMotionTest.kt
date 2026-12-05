package com.simad.global_search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.simad.global_search.feature.search.presentation.CalculationAnswerDisplay
import com.simad.global_search.feature.search.ui.elements.CalculationDraftSearchElement
import com.simad.global_search.feature.search.ui.elements.CalculationSearchElement
import com.simad.global_search.feature.search.ui.elements.DraftResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class CalculationSurfaceMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun draftExtendsWithOneRoundedOuterContour() {
        val fieldColor = Color(0xFF112233)
        var response by mutableStateOf<DraftResponse?>(null)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surfaceContainer = fieldColor, errorContainer = Color.Red)) {
                Box(Modifier.width(320.dp).background(Color.White)) {
                    CalculationDraftSearchElement(
                        input = TextFieldValue("1/0"),
                        response = response,
                        requestFocus = false,
                        numericKeyboard = false,
                        modifier = Modifier.testTag("draft"),
                        onFocus = {},
                        onInput = {},
                        onRemove = {},
                    )
                }
            }
        }
        val draft = compose.onNodeWithTag("draft")
        val fieldHeight = draft.fetchSemanticsNode().size.height
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { response = DraftResponse(answers = emptyList(), problem = "Division by zero") }
        compose.mainClock.advanceTimeBy(96)
        val growing = draft.captureToImage().toPixelMap()
        assertTrue(growing.height > fieldHeight + 4)
        assertEquals(fieldColor, growing[3, fieldHeight])
        assertEquals(fieldColor, growing[growing.width / 2, growing.height - 4])
        assertEquals(Color.White, growing[3, growing.height - 4])
        compose.mainClock.advanceTimeBy(280)
        val settled = draft.captureToImage().toPixelMap()
        assertEquals(Color.Red, settled[settled.width / 2, settled.height - 4])
        assertEquals(Color.White, settled[3, settled.height - 4])
    }

    @Test
    fun errorTextIsRetainedWhileTheSameSurfaceGrowsIntoTheAnswer() {
        val system = "a = 3\nb = 2\nc = 1"
        var answer by mutableStateOf<CalculationAnswerDisplay?>(null)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    CalculationSearchElement(
                        answer = answer,
                        problem = "Division by zero".takeIf { answer == null },
                        modifier = Modifier.testTag("feedback"),
                        onClick = {},
                    )
                }
            }
        }
        val feedback = compose.onNodeWithTag("feedback")
        val initial = feedback.fetchSemanticsNode()
        val initialHeight = initial.size.height
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            answer = CalculationAnswerDisplay(system, fraction = null, scientific = null, subtitle = null, monospaced = true, copied = false)
        }
        repeat(6) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        val halfway = feedback.fetchSemanticsNode()
        val halfwayHeight = halfway.size.height
        compose.onNodeWithText("Division by zero").assertExists()
        compose.mainClock.advanceTimeBy(280)
        val settled = feedback.fetchSemanticsNode()
        compose.onNodeWithText("Division by zero").assertDoesNotExist()
        compose.onNodeWithText(system).assertExists()
        assertEquals(initial.id, halfway.id)
        assertEquals(initial.id, settled.id)
        val heights = "Measured ${initialHeight}px, ${halfwayHeight}px, ${settled.size.height}px"
        assertTrue(heights, initialHeight < halfwayHeight)
        assertTrue(heights, halfwayHeight < settled.size.height)
    }
}
