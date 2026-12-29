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
    fun defaultProviderLaunchKeepsFocusAndSettingsHaveNoProviderHelp() {
        repeat(3) {
            launch()
            compose.onNode(hasSetTextAction()).assertIsFocused()
            compose.onNode(isDialog()).assertDoesNotExist()
        }
        compose.openGlobalSearchSettings()

        compose.onNodeWithText(context.getString(R.string.settings_search_sources)).assertIsDisplayed()
        compose.onNodeWithText("Default global search").assertDoesNotExist()
        compose.onNodeWithText("Android app permissions").assertDoesNotExist()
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
