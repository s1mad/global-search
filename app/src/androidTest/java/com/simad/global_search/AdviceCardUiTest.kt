package com.simad.global_search

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.simad.global_search.ui.components.AdviceAction
import com.simad.global_search.ui.components.AdviceCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdviceCardUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun textAndActionsKeepTheirInsetsAsLabelsGrow() {
        val scale = mutableStateOf(1f)
        val count = mutableStateOf(0)
        val primary = AdviceAction("Adjust columns") {}
        val secondary = AdviceAction("Do not suggest") {}
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                MaterialTheme {
                    AdviceCard(
                        text = "More text fits in a single column.",
                        modifier = Modifier.width(320.dp).testTag("advice"),
                        primary = primary.takeIf { count.value > 0 },
                        secondary = secondary.takeIf { count.value == 2 },
                    )
                }
            }
        }
        val textInset = with(compose.density) { 20.dp.toPx() }
        val actionInset = with(compose.density) { 8.dp.toPx() }
        for (fontScale in listOf(1f, 2f)) {
            scale.value = fontScale
            for (actions in 0..2) {
                count.value = actions
                val card = compose.onNodeWithTag("advice").fetchSemanticsNode().boundsInRoot
                val text = compose.onNodeWithText("More text fits in a single column.").fetchSemanticsNode().boundsInRoot
                assertEquals(textInset, text.top - card.top, 1f)
                assertEquals(textInset, text.left - card.left, 1f)
                if (actions == 0) {
                    assertEquals(textInset, card.bottom - text.bottom, 1f)
                    continue
                }
                val button = compose.onNodeWithText(primary.label).fetchSemanticsNode().boundsInRoot
                assertEquals(actionInset, card.bottom - button.bottom, 1f)
                assertEquals(actionInset, card.right - button.right, 1f)
                if (actions == 1) {
                    assertEquals(actionInset, button.left - card.left, 1f)
                } else {
                    val dismiss = compose.onNodeWithText(secondary.label).fetchSemanticsNode().boundsInRoot
                    assertEquals(actionInset, dismiss.left - card.left, 1f)
                    if (fontScale == 2f) {
                        assertTrue(dismiss.bottom <= button.top)
                    } else {
                        assertEquals(dismiss.top, button.top, 1f)
                    }
                }
            }
        }
    }
}
