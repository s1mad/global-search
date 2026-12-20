package com.simad.global_search

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.search.ui.elements.SearchEmptyNotice
import com.simad.global_search.feature.settings.ui.components.SettingsIconPreview
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccessibilityUiTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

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
    fun emptySearchAnnouncesTheFinalStatusWithoutMovingFocus() {
        compose.setContent { MaterialTheme { SearchEmptyNotice(R.string.search_no_matches) } }
        compose
            .onNodeWithText(context.getString(R.string.search_no_matches))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
