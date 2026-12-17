package com.simad.global_search

import android.app.Activity
import android.app.Application
import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.defaultsearch.DefaultSearchAvailability
import com.simad.global_search.feature.defaultsearch.DefaultSearchPage
import com.simad.global_search.feature.defaultsearch.DefaultSearchTarget
import com.simad.global_search.feature.defaultsearch.DefaultSearchViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DefaultSearchSettingsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrument get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrument.targetContext
    private val app get() = context.applicationContext as Application
    private lateinit var fixture: DefaultSearchFixture
    private var activity: SearchActivity? = null
    private val input get() = compose.onNode(hasSetTextAction())
    private val offer get() = compose.onNodeWithTag("defaultSearchOffer")

    @Before
    fun prepare() {
        fixture = DefaultSearchFixture()
        app.registerActivityLifecycleCallbacks(fixture)
    }

    @After
    fun cleanup() {
        finishActivity()
        instrument.waitForIdleSync()
        app.unregisterActivityLifecycleCallbacks(fixture)
    }

    @Test
    fun repeatedSearchLaunchesLeaveProviderHelpInSettings() {
        repeat(3) {
            launch()
            input.assertIsFocused()
            offer.assertDoesNotExist()
        }
        assertEquals(0, fixture.inspections)
        input.performTextInput("camera")
        input.assertTextEquals("camera")

        openHelp()
        compose.onNodeWithText(context.getString(R.string.default_search_direct)).assertIsDisplayed()
        settingsButton.assertIsDisplayed()
        assertEquals(1, fixture.inspections)
    }

    @Test
    fun unsupportedLauncherShowsHelpWithoutASettingsButton() {
        fixture.availability = DefaultSearchAvailability(selected = false, target = null, isXiaomiLauncher = false)
        launch()
        openHelp()

        compose.onNodeWithText(context.getString(R.string.default_search_unavailable)).assertIsDisplayed()
        settingsButton.assertDoesNotExist()
    }

    @Test
    fun xiaomiWithoutAnExportedScreenShowsInstructionsInSettings() {
        fixture.availability = DefaultSearchAvailability(selected = false, target = null, isXiaomiLauncher = true)
        repeat(2) {
            launch()
            offer.assertDoesNotExist()
        }
        assertEquals(0, fixture.inspections)
        openHelp()

        val instructions = compose.onNodeWithText(context.getString(R.string.default_search_xiaomi_instructions))
        instructions.assertIsDisplayed()
        settingsButton.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.close_help)).performClick()
        instructions.assertDoesNotExist()
    }

    private val settingsButton get() = compose.onNode(hasText(context.getString(R.string.default_search_open)) and hasClickAction())

    private fun openHelp() {
        compose.openGlobalSearchSettings()
        val help = hasText(context.getString(R.string.default_search_title)) and hasClickAction()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(help)
        compose.onNode(help).performClick()
    }

    private fun launch() {
        finishActivity()
        activity = instrument.startActivitySync(
            Intent(context, SearchActivity::class.java)
                .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        ) as SearchActivity
        compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun finishActivity() {
        activity?.let { current -> instrument.runOnMainSync { current.finish() } }
        activity = null
    }

    private class DefaultSearchFixture : Application.ActivityLifecycleCallbacks {
        @Volatile
        var availability = DefaultSearchAvailability(
            selected = false,
            target = DefaultSearchTarget(DefaultSearchPage.SearchSettings, "com.android.settings", "com.android.settings.SearchSettings"),
            isXiaomiLauncher = false,
        )

        @Volatile
        var inspections = 0
            private set

        override fun onActivityCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) {
            if (activity !is SearchActivity) return
            val factory = viewModelFactory {
                initializer {
                    DefaultSearchViewModel(
                        SavedStateHandle(),
                        inspect = {
                            inspections++
                            availability
                        },
                    )
                }
            }
            ViewModelProvider(activity, factory)[DefaultSearchViewModel::class]
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
