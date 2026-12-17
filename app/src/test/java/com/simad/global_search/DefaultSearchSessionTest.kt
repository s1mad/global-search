package com.simad.global_search

import androidx.lifecycle.SavedStateHandle
import com.simad.global_search.feature.defaultsearch.DefaultSearchAvailability
import com.simad.global_search.feature.defaultsearch.DefaultSearchPage
import com.simad.global_search.feature.defaultsearch.DefaultSearchTarget
import com.simad.global_search.feature.defaultsearch.DefaultSearchViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSearchSessionTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun newIntentClearsVisibleHelpAndCancelsPendingInspection() = runTest {
        val pending = CompletableDeferred<DefaultSearchAvailability>()
        var availability = CompletableDeferred(androidSettings)
        val model = model(inspect = { availability.await() })
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()
        assertEquals(1, model.state.value?.sessionId)

        availability = pending
        model.openFromSettings(1)
        runCurrent()
        model.startSession(2, restored = false)
        assertNull(model.state.value)
        pending.complete(androidSettings)
        runCurrent()
        assertNull(model.state.value)
    }

    @Test
    fun recreationRestoresManuallyOpenedHelp() = runTest {
        val saved = SavedStateHandle()
        val model = model(saved)
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()
        val original = requireNotNull(model.state.value)

        val recreated = model(saved)
        recreated.startSession(1, restored = true)
        runCurrent()
        assertEquals(original, recreated.state.value)
    }

    @Test
    fun unsupportedLauncherShowsHelpWithoutALaunchButton() = runTest {
        val model = model(inspect = { DefaultSearchAvailability(selected = false, target = null, isXiaomiLauncher = false) })
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()

        assertEquals(R.string.default_search_unavailable, model.state.value?.body)
        assertNull(model.state.value?.extra)
        assertNull(model.state.value?.target)
    }

    @Test
    fun xiaomiWithoutAnExportedScreenShowsManualInstructions() = runTest {
        val model = model(inspect = { DefaultSearchAvailability(selected = false, target = null, isXiaomiLauncher = true) })
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()

        assertEquals(R.string.default_search_xiaomi_instructions, model.state.value?.body)
        assertNull(model.state.value?.target)
    }

    @Test
    fun xiaomiManualHelpRetainsInstructionsWhenOpeningLauncherSettingsFails() = runTest {
        val target = DefaultSearchTarget(DefaultSearchPage.XiaomiLauncher, "com.miui.home", "com.miui.home.Settings")
        val model = model(inspect = { DefaultSearchAvailability(selected = false, target = target, isXiaomiLauncher = true) })
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()
        val help = requireNotNull(model.state.value)
        assertEquals(target, help.target)
        assertEquals(R.string.default_search_xiaomi_instructions, help.extra)

        model.dismiss(1)
        model.openManualSettings(1, requireNotNull(help.target), help.extra) {
            assertEquals(target, it)
            false
        }
        assertEquals(R.string.default_search_unavailable, model.state.value?.body)
        assertEquals(help.extra, model.state.value?.extra)
        assertNull(model.state.value?.target)
    }

    @Test
    fun nextManualOpeningChecksWhetherTheProviderWasSelected() = runTest {
        var availability = androidSettings
        val model = model(inspect = { availability })
        model.startSession(1, restored = false)
        model.openFromSettings(1)
        runCurrent()
        val help = requireNotNull(model.state.value)

        model.dismiss(1)
        model.openManualSettings(1, requireNotNull(help.target), help.extra) {
            assertEquals(androidSettings.target, it)
            availability = androidSettings.copy(selected = true, target = null)
            true
        }
        assertNull(model.state.value)
        model.openFromSettings(1)
        runCurrent()

        assertEquals(R.string.default_search_selected, model.state.value?.body)
        assertNull(model.state.value?.target)
    }

    private fun model(
        saved: SavedStateHandle = SavedStateHandle(),
        inspect: suspend () -> DefaultSearchAvailability = { androidSettings },
    ) = DefaultSearchViewModel(saved, inspect)

    private val androidSettings = DefaultSearchAvailability(
        selected = false,
        target = DefaultSearchTarget(DefaultSearchPage.SearchSettings, "com.android.settings", "com.android.settings.Settings"),
        isXiaomiLauncher = false,
    )
}
