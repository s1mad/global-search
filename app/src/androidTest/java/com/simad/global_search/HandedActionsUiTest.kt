package com.simad.global_search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.ui.components.AdviceAction
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppTheme
import com.simad.global_search.ui.theme.appearanceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class HandedActionsUiTest {
    @get:Rule val compose = createComposeRule()

    private val preferences = MutableStateFlow(SearchPreferences())
    private val direction = mutableStateOf(LayoutDirection.Ltr)

    @Test
    fun confirmationButtonsFollowTheChosenPhysicalHand() {
        var confirmed = false
        show {
            InfoDialog(
                title = "Confirmation",
                text = "Continue with the requested action?",
                dismiss = {},
                confirmLabel = "Proceed",
                dismissLabel = "Dismiss",
                confirm = { confirmed = true },
            )
        }
        verifyLeftToRightOrder("Dismiss", "Proceed")

        compose.onNodeWithText("Proceed").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(confirmed) }
    }

    @Test
    fun settingsActionsKeepHandlersWhenMirrored() {
        val clicks = mutableListOf<String>()
        show {
            SettingsActions(
                secondary = "Delete",
                primary = "Save",
                onSecondary = { clicks += "delete" },
                onPrimary = { clicks += "save" },
            )
        }
        verifyLeftToRightOrder("Delete", "Save")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf("save", "delete"), clicks) }
    }

    @Test
    fun columnAdviceKeepsItsMainActionAtTheChosenPhysicalEdge() {
        show {
            AdviceCard(
                text = "Adjust columns?",
                primary = AdviceAction("Adjust") {},
                secondary = AdviceAction("Dismiss") {},
            )
        }
        verifyLeftToRightOrder("Dismiss", "Adjust")
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            val scope = rememberCoroutineScope()
            val appearance = remember(scope) { preferences.appearanceState(scope) }
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                AppTheme(appearanceState = appearance, content = content)
            }
        }
    }

    private fun verifyLeftToRightOrder(vararg rightHandedOrder: String) {
        for (layoutDirection in LayoutDirection.entries) {
            for (leftHanded in listOf(false, true)) {
                compose.runOnIdle {
                    preferences.update { it.copy(leftHanded = leftHanded) }
                    direction.value = layoutDirection
                }
                val expected = if (leftHanded) rightHandedOrder.reversed() else rightHandedOrder.toList()
                compose.waitUntil(5000) {
                    val centers = expected.map {
                        compose
                            .onNodeWithText(it)
                            .fetchSemanticsNode()
                            .boundsInRoot.center
                    }
                    centers.zipWithNext().all { (left, right) -> left.x < right.x }
                }
            }
        }
    }
}
