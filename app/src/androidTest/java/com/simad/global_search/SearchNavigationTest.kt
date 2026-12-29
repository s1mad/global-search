package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.view.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SearchNavigationTest {
    @Test
    fun recreationKeepsTheQuerySourceCursorAndKeyboard() {
        input.performTextReplacement("calc: 2+2")
        input.performTextInputSelection(
            androidx.compose.ui.text
                .TextRange(7),
        )
        activity = instrument.recreateSearchActivity(activity)
        compose.waitForIdle()
        input.assertTextEquals("calc: 2+2").assertIsFocused()
        val selection = input.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(
            androidx.compose.ui.text
                .TextRange(7),
            selection,
        )
        compose.waitUntil(5000) {
            var visible = false
            instrument.runOnMainSync {
                visible = activity.window.decorView.rootWindowInsets?.isVisible(
                    WindowInsets.Type.ime(),
                ) ==
                    true
            }
            visible
        }
    }

    @get:Rule val compose = createEmptyComposeRule()
    private val instrument
        get() = InstrumentationRegistry.getInstrumentation()

    private val context
        get() = instrument.targetContext

    private lateinit var activity: SearchWindowActivity
    private val input
        get() = compose.onNode(hasSetTextAction())

    private val verticalGrid = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
    private val settingsEntry = globalSearchSettingsCard

    @Before
    fun launch() {
        activity = launchSearch()
    }

    @After
    fun finish() {
        if (::activity.isInitialized) instrument.runOnMainSync { activity.finish() }
    }

    private fun launchSearch(query: String = "") = instrument.startActivitySync(
        Intent(
            context,
            SearchWindowActivity::class.java,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
            .putExtra(
                SearchManager.QUERY,
                query,
            ),
    ) as SearchWindowActivity

    private fun currentInput(expected: String) {
        compose.waitUntil(5000) {
            activity.window.decorView.rootWindowInsets?.isVisible(
                WindowInsets.Type.ime(),
            ) == true &&
                compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1
        }
        input.assertIsFocused()
        assertEquals(
            expected,
            input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text,
        )
    }

    private fun openSettings() = compose.openGlobalSearchSettings()

    @Test
    fun hiddenHomeSettingsCanBeOpenedByPullingAndSearching() {
        val historyPage = compose.onNodeWithText("Search & results")
        val toggle = compose.onNodeWithText("Settings on the home screen")

        fun openSearchPreferences() {
            compose.openSourceSettings("Settings in results")
            toggle.assertIsDisplayed()
        }

        openSettings()
        openSearchPreferences()
        val slider = compose.onNode(
            hasContentDescription(activity.getString(R.string.settings_app_rows)) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress),
        )
        val back = compose.onNodeWithContentDescription("Back")
        back.performClick()
        compose.openSettingsRow("Apps")
        val originalRows = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        val grid = compose.onNode(verticalGrid)
        val density = activity.resources.displayMetrics.density

        fun dragResults(distance: Int) {
            val visibleBottom = input.fetchSemanticsNode().boundsInRoot.top - grid.fetchSemanticsNode().boundsInRoot.top
            val start = visibleBottom - (16 + distance.coerceAtLeast(0)) * density
            grid.performTouchInput {
                val origin = Offset(centerX, start)
                swipe(origin, origin.copy(y = start + distance * density), durationMillis = 500)
            }
        }

        try {
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
            back.performClick()
            compose.openSettingsRow("Settings in results")
            if (toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == androidx.compose.ui.state.ToggleableState.On) {
                toggle.performSemanticsAction(SemanticsActions.OnClick)
            }
            toggle.assertIsOff()
            repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
            currentInput("")
            compose.onNode(settingsEntry).assertDoesNotExist()
            dragResults(distance = -60)
            historyPage.assertDoesNotExist()
            currentInput("")
            dragResults(distance = -310)
            compose.waitUntil(5000) { runCatching { historyPage.isDisplayed() }.getOrDefault(false) }
            compose.onNodeWithContentDescription("Back").performClick()
            currentInput("")
            dragResults(distance = 140)
            compose.waitUntil(5000) {
                activity.window.decorView.rootWindowInsets
                    ?.isVisible(WindowInsets.Type.ime()) == false
            }
            input.assertIsFocused()
            assertEquals("", input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            historyPage.assertDoesNotExist()
            dragResults(distance = -310)
            compose.waitUntil(5000) { runCatching { historyPage.isDisplayed() }.getOrDefault(false) }
            compose.onNodeWithContentDescription("Back").performClick()
            currentInput("")
            input.performTextReplacement("app settings")
            val settingsResult = compose.onNode(settingsEntry)
            compose.waitUntil(5000) { settingsResult.isDisplayed() }
            settingsResult.performClick()
            historyPage.assertIsDisplayed()
        } finally {
            if (!runCatching { historyPage.isDisplayed() }.getOrDefault(false)) {
                activity = instrument.startActivitySync(
                    Intent(context, SearchWindowActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .setAction(SearchManager.INTENT_ACTION_SEARCH_SETTINGS),
                ) as SearchWindowActivity
            }
            compose.waitUntil(5000) { runCatching { historyPage.isDisplayed() }.getOrDefault(false) }
            compose.openSourceSettings("Apps")
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(originalRows) }
            back.performClick()
            compose.openSettingsRow("Settings in results")
            if (toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == androidx.compose.ui.state.ToggleableState.Off) {
                toggle.performSemanticsAction(SemanticsActions.OnClick)
            }
            toggle.assertIsOn()
        }
    }

    @Test
    fun internalSettingsOpenWithoutChangingValuesAndPreserveSearch() {
        for (
        (query, title, destination) in
        listOf(
            Triple(
                "левша",
                "Left-handed mode",
                "Left-handed mode",
            ),
            Triple(
                "typo tolerance",
                "Typo tolerance",
                "Typo tolerance",
            ),
            Triple(
                "календарь",
                "Calendar",
                "Search sources",
            ),
        )
        ) {
            input.performTextReplacement(query)
            val settingCard = hasText(title) and hasText("Global Search")
            val result = compose.onNode(settingCard)
            compose.waitUntil(5000) {
                compose
                    .onAllNodes(
                        settingCard,
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose
                .onNode(
                    verticalGrid,
                ).performScrollToNode(settingCard)
            result.assertIsDisplayed().performClick()
            compose.onNodeWithText(destination).assertIsDisplayed()
            if (query == "календарь") compose.onNodeWithText(title).assertIsDisplayed()
            if (query == "левша") compose.onNodeWithText(destination).assertIsOff()
            compose.onNodeWithText("Search coverage").assertDoesNotExist()
            val back = compose.onNodeWithContentDescription("Back")
            back.performClick()
            if (query == "typo tolerance") {
                compose.onNodeWithText("Search & results").assertIsDisplayed()
                back.performClick()
            } else if (query == "левша" || query == "календарь") {
                back.performClick()
            }
            currentInput(query)
        }
    }
}
