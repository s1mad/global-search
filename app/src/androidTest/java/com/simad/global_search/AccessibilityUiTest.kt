package com.simad.global_search

import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.search.presentation.CalculationAnswerDisplay
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchRowBadge
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.ui.elements.CalculationResponse
import com.simad.global_search.feature.search.ui.elements.CalculationResponseSurface
import com.simad.global_search.feature.search.ui.elements.SearchElementVariant
import com.simad.global_search.feature.search.ui.elements.SearchEmptyNotice
import com.simad.global_search.feature.search.ui.elements.SearchRowResult
import com.simad.global_search.feature.search.ui.input.MathKeyboard
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsIconPreview
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccessibilityUiTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun copyButtonsIdentifyEachAnswerWithoutHidingItsText() {
        var copiedIndex = -1
        val answers = listOf("127", "458").map { title ->
            CalculationAnswerDisplay(title, fraction = null, scientific = null, subtitle = null, monospaced = false, copied = false)
        }
        compose.setContent {
            MaterialTheme {
                CalculationResponseSurface(
                    shape = RectangleShape,
                    response = CalculationResponse(answers, problem = null),
                    alignment = Alignment.TopStart,
                    draftNumber = 3,
                    onCopy = { index -> { copiedIndex = index } },
                )
            }
        }
        answers.forEachIndexed { index, answer ->
            compose.onNodeWithText(answer.title).assertHasNoClickAction()
            compose.onNodeWithContentDescription(context.getString(R.string.copy_draft_answer, index + 1, 3)).performClick()
            compose.runOnIdle { assertEquals(index, copiedIndex) }
        }
    }

    @Test
    fun settingsExposePageTitleAndNoActionOnPreview() {
        compose.setContent {
            MaterialTheme {
                SettingsPageLayout(title = "Appearance", onBack = {}) {
                    SettingsIconPreview(iconSize = 48, cornerRadius = 0f)
                }
            }
        }
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Appearance")).assertExists()
        compose.onNodeWithText("Appearance").assert(heading)
        compose.onNodeWithText(context.getString(R.string.app_name)).assertHasNoClickAction()
    }

    @Test
    fun contextMenuOnlyExposesItsOptionsAndCloseButton() {
        var dismissed = false
        compose.setContent {
            MaterialTheme {
                ContextMenuDialog(
                    expanded = true,
                    title = "Menu",
                    onDismiss = { dismissed = true },
                    options = listOf(ContextMenuOption(title = "Option") {}),
                )
            }
        }
        compose.onNodeWithText("Menu").assert(heading)
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        compose.onNodeWithText(context.getString(R.string.close_help)).performClick()
        compose.runOnIdle { assertTrue(dismissed) }
    }

    @Test
    fun openMenuUsesUpdatedContentAndCallbacks() {
        val updated = mutableStateOf(false)
        val events = mutableListOf<String>()
        compose.setContent {
            val title = if (updated.value) "New" else "Old"
            MaterialTheme {
                ContextMenuDialog(
                    expanded = true,
                    title = title,
                    onDismiss = { events += "dismiss $title" },
                    onBack = { events += "back $title" },
                    options = listOf(ContextMenuOption(title = "Choose $title") { events += "choose $title" }),
                    dismissOnSelection = updated.value,
                )
            }
        }
        compose.onNodeWithText("Old").assert(heading)
        compose.runOnIdle { updated.value = true }
        compose.onNodeWithText("New").assert(heading)
        compose.onNodeWithText("Choose New").performClick()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.runOnIdle { assertEquals(listOf("dismiss New", "choose New", "back New"), events) }
    }

    @Test
    fun menuReceivesHardwareKeysAndHandlesBack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val open = mutableStateOf(true)
        var selections = 0
        var backs = 0
        compose.setContent {
            MaterialTheme {
                ContextMenuDialog(
                    expanded = open.value,
                    title = "Menu",
                    onDismiss = { open.value = false },
                    onBack = {
                        backs++
                        open.value = false
                    },
                    options = listOf(ContextMenuOption(title = "Option") { selections++ }),
                )
            }
        }
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        compose.runOnIdle {
            assertEquals(1, selections)
            assertEquals(false, open.value)
            open.value = true
        }
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(false, open.value)
        }
    }

    @Test
    fun mathKeysDescribeTheirActionsAndKeepTheDisplayedOperator() {
        var inserted = ""
        compose.setContent {
            MaterialTheme {
                MathKeyboard(numeric = false, onToggle = {}, onInsert = { text, _ -> inserted = text })
            }
        }
        compose.onNodeWithContentDescription(context.getString(R.string.math_numeric_keyboard)).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.math_divide)).performClick()
        compose.runOnIdle { assertEquals("/", inserted) }
        compose.onNodeWithContentDescription(context.getString(R.string.more_math_operators)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.math_root)).performClick()
        compose.runOnIdle { assertEquals("sqrt()", inserted) }
        compose.onNodeWithText("√").assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.math_hide_operators)).performClick()
        compose.onNodeWithText("√").assertDoesNotExist()
    }

    @Test
    fun contactAnnouncesItsNameWithoutInitialsAndReportsCopying() {
        val copied = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                SearchRowResult(
                    resultId = "contact",
                    card = SearchRowCard(
                        title = SearchCardText.Plain("Anna Lee"),
                        subtitle = SearchCardText.Plain("123"),
                        badge = if (copied.value) SearchRowBadge.Copied else SearchRowBadge.Text("AL"),
                    ),
                    variant = SearchElementVariant.Row,
                    shape = SearchElementShape.Single,
                    selected = false,
                    onAction = {},
                )
            }
        }
        val row = compose.onNodeWithText("Anna Lee")
        row.assertTextEquals("Anna Lee", "123")
        compose.runOnIdle { copied.value = true }
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.copied)))
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.runOnIdle { copied.value = false }
        row.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun emptySearchAnnouncesTheFinalStatusWithoutMovingFocus() {
        compose.setContent { MaterialTheme { SearchEmptyNotice(R.string.search_no_matches) } }
        compose
            .onNodeWithText(context.getString(R.string.search_no_matches))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
