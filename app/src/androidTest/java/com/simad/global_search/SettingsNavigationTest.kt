package com.simad.global_search

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.SettingsNavigation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tappingALinkTwiceBeforeRecompositionAddsOnlyOnePage() {
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                )
            }
        }
        val link = compose.onNodeWithText("Search services").fetchSemanticsNode()
        val click = checkNotNull(link.config[SemanticsActions.OnClick].action)
        compose.runOnIdle {
            click()
            click()
        }
        compose.onNodeWithText("Add a website").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("User aliases").assertIsDisplayed()
    }

    @Test
    fun scrollBelongsToTheSettingsEntryUntilItIsClosed() {
        val services = List(32) { index ->
            SearchService(id = "site-$index", title = "Website $index", destination = SearchServiceDestination.Url("https://example.com/?q={query}"))
        }
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = SearchPreferences(searchServices = services)),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Search services").performClick()
        val first = compose.onNodeWithText("Website 0")
        val last = compose.onNodeWithText("Website 31")
        val firstAtOpening = first.fetchSemanticsNode().boundsInRoot.top
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Website 31"))
        val lastAtEditorOpening = last.fetchSemanticsNode().boundsInRoot.top
        first.assertDoesNotExist()
        compose.onNodeWithContentDescription("Edit Website 31").performClick()
        compose.onNodeWithText("Search service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        last.assertIsDisplayed()
        assertEquals(lastAtEditorOpening, last.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Search services").performClick()
        first.assertIsDisplayed()
        assertEquals(firstAtOpening, first.fetchSemanticsNode().boundsInRoot.top, 1f)
        last.assertDoesNotExist()
    }
}
