package com.simad.global_search

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.defaultsearch.DefaultSearchAvailability
import com.simad.global_search.feature.defaultsearch.DefaultSearchDialogHost
import com.simad.global_search.feature.defaultsearch.DefaultSearchPage
import com.simad.global_search.feature.defaultsearch.DefaultSearchTarget
import com.simad.global_search.feature.defaultsearch.DefaultSearchViewModel
import com.simad.global_search.feature.defaultsearch.openDefaultSearchSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DefaultSearchDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun bothSettingsRoutesLaunchOutsideTheSearchTask() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var opened: Intent? = null
        val adapter = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) {
                opened = intent
            }
        }
        for ((page, action) in listOf(
            DefaultSearchPage.SearchSettings to Settings.ACTION_SEARCH_SETTINGS,
            DefaultSearchPage.XiaomiLauncher to Intent.ACTION_APPLICATION_PREFERENCES,
        )) {
            assertTrue(adapter.openDefaultSearchSettings(target(page)))
            val intent = checkNotNull(opened)
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
            assertEquals(action, intent.action)
            assertEquals(target(page).packageName, intent.component?.packageName)
            assertEquals(target(page).className, intent.component?.className)
        }
    }

    @Test
    fun failureFromAndroidAdapterReplacesTheClosingDialogWithDismissibleHelp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val adapter = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent): Unit = throw ActivityNotFoundException()
        }
        val model = DefaultSearchViewModel(
            SavedStateHandle(),
            inspect = { DefaultSearchAvailability(selected = false, target(DefaultSearchPage.SearchSettings), isXiaomiLauncher = false) },
        )
        compose.setContent {
            val state by model.state.collectAsState()
            MaterialTheme {
                state?.let { dialog ->
                    DefaultSearchDialogHost(
                        dialog = dialog,
                        onDismiss = { model.dismiss(1) },
                        onOpenSettings = { requested ->
                            model.openManualSettings(1, requested, dialog.extra, adapter::openDefaultSearchSettings)
                        },
                    )
                }
            }
        }
        compose.runOnIdle {
            model.startSession(1, restored = false)
            model.openFromSettings(1)
        }
        compose.onNodeWithText(context.getString(R.string.default_search_open)).performClick()
        val message = compose.onNodeWithText(context.getString(R.string.default_search_unavailable))
        message.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.close_help)).performClick()
        message.assertDoesNotExist()
    }

    private fun target(page: DefaultSearchPage) = when (page) {
        DefaultSearchPage.SearchSettings -> DefaultSearchTarget(page, "com.android.settings", "com.android.settings.Settings")
        DefaultSearchPage.XiaomiLauncher -> DefaultSearchTarget(page, "com.miui.home", "com.miui.home.Settings")
    }
}
