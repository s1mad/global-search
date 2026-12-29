package com.simad.global_search

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode

internal val globalSearchSettingsCard = hasClickAction() and hasText("Global Search settings")

internal fun ComposeTestRule.openGlobalSearchSettings() {
    val grid = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
    val query = onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText]
    if (query.isBlank()) {
        grid.performScrollToNode(globalSearchSettingsCard)
        onNode(globalSearchSettingsCard).performClick()
    } else {
        val label = "Open Global Search settings"
        val hasSettingsAction = SemanticsMatcher(label) { node ->
            node.config
                .getOrNull(SemanticsActions.CustomActions)
                .orEmpty()
                .any { it.label == label }
        }
        val action = onNode(hasSettingsAction)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
            .single { it.label == label }
        runOnIdle { check(action.action()) }
    }
}

internal fun ComposeTestRule.openSettingsRow(label: String) {
    val row = hasText(label) and hasClickAction()
    onNode(hasScrollAction()).performScrollToNode(row)
    onNode(row).performClick()
}

internal fun ComposeTestRule.openSourceSettings(label: String) {
    openSettingsRow("Search sources")
    openSettingsRow(label)
}
