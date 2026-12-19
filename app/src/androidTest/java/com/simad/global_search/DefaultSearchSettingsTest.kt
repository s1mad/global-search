package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Rule
import org.junit.Test

class DefaultSearchSettingsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrument get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrument.targetContext
    private var activity: SearchWindowActivity? = null

    @After
    fun finishActivity() {
        activity?.let { current -> instrument.runOnMainSync { current.finish() } }
        activity = null
    }

    @Test
    fun providerHelpOpensFromTheLastSettingsRow() {
        repeat(3) {
            launch()
            compose.onNode(hasSetTextAction()).assertIsFocused()
            compose.onNode(isDialog()).assertDoesNotExist()
        }
        compose.openGlobalSearchSettings()

        val title = context.getString(R.string.default_search_title)
        val helpButton = hasContentDescription(context.getString(R.string.help_about, title)) and hasClickAction()
        val dialogContent = hasAnyAncestor(isDialog())
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(helpButton)
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNode(hasText(title) and hasClickAction()).assertDoesNotExist()
        compose.onNode(helpButton).performClick()

        compose.onNode(hasText(title) and dialogContent).assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.default_search_help)) and dialogContent).assertIsDisplayed()
        compose.onAllNodes(dialogContent and hasClickAction()).assertCountEquals(1)
        compose.onNode(hasText(context.getString(R.string.close_help)) and dialogContent).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNode(helpButton).assertIsDisplayed()
    }

    private fun launch() {
        finishActivity()
        activity = instrument.startActivitySync(
            Intent(context, SearchWindowActivity::class.java)
                .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        ) as SearchWindowActivity
        compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}
