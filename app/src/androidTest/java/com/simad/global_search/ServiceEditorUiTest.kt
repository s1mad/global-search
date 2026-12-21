package com.simad.global_search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.services.ServiceEditor
import com.simad.global_search.feature.settings.ui.services.rememberServiceEditorEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ServiceEditorUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun largeTextKeepsUrlCorrectionReachableAndSaveVisibleInShortWindow() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = context.getString(R.string.search_service_name)
        val address = context.getString(R.string.search_service_url)
        val spaces = context.getString(R.string.search_service_url_spaces)
        val correction = context.getString(R.string.search_service_url_encode_spaces)
        val save = compose.onNodeWithText(context.getString(R.string.save_search_service))
        var saved: SearchService? = null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                MaterialTheme {
                    Box(Modifier.size(320.dp, 380.dp).consumeWindowInsets(WindowInsets.ime)) {
                        val draft = checkNotNull(rememberServiceEditorEntry(SettingsDestination.NewWebsiteService, SettingsUiState()))
                        ServiceEditor(draft, null, null, onChooseApp = {}, onBack = {}, onSave = { saved = it }, onRemove = {})
                    }
                }
            }
        }
        compose.onNode(hasSetTextAction() and hasText(name)).performScrollTo().performTextReplacement("Example")
        compose.onNode(hasSetTextAction() and hasText(address)).performScrollTo().performTextReplacement("ftp://example.com/my search?q={query}")
        val field = compose.onNodeWithContentDescription(address)
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, context.getString(R.string.search_service_url_scheme)))
        compose.onNodeWithText(correction).assertDoesNotExist()
        save.assertIsNotEnabled()
        field.performScrollTo().performTextReplacement("http://example.com/my search?q={query}")
        save.assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription(name).assertExists()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, spaces))
        compose.onNodeWithContentDescription(context.getString(R.string.clear_search_service_name)).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.clear_search_service_url)).assertExists()
        compose.onNodeWithText(spaces).performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText(correction)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(correction).assertDoesNotExist()
        field.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        save.assertIsDisplayed().assertIsEnabled()
        compose
            .onNodeWithText(context.getString(R.string.search_service_url_use_https))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        save.assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals("Example", saved?.title)
            assertEquals(SearchServiceDestination.Url("https://example.com/my%20search?q={query}"), saved?.destination)
        }
    }
}
