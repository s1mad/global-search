package com.simad.global_search

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import androidx.savedstate.read
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import androidx.savedstate.write
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.navigation.AppNavigationSavedState
import com.simad.global_search.navigation.AppPage
import com.simad.global_search.navigation.SettingsEntry
import com.simad.global_search.ui.navigation.AnimatedPageHost
import com.simad.global_search.ui.theme.LocalAnimationPolicy
import kotlinx.serialization.PolymorphicSerializer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppNavigationStateTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun rootStackDecodesWithThePreviousPackageName() {
        val settings = SettingsEntry(destination = SettingsDestination.Page(section = SettingsSection.SERVICES))
        val saved = encodeToSavedState(
            serializer = NavBackStackSerializer(NavKeySerializer<NavKey>()),
            value = NavBackStack<NavKey>(AppPage.SEARCH, settings),
        )
        saved.read { getSavedState("0") }.write { putString("type", "com.simad.global_search.app.navigation.AppPage") }
        saved.read { getSavedState("1") }.write { putString("type", "com.simad.global_search.app.navigation.SettingsEntry") }
        val restored = decodeFromSavedState(
            deserializer = NavBackStackSerializer(PolymorphicSerializer(NavKey::class)),
            savedState = saved,
            configuration = AppNavigationSavedState,
        )
        assertEquals(listOf(AppPage.SEARCH, settings), restored.toList())
    }

    @Test
    fun replacingTheSessionClearsThePreviousSettingsViewModel() {
        val launchId = mutableIntStateOf(1)
        val cleared = mutableListOf<Int>()
        compose.setContent {
            val session = launchId.intValue
            val backStack = remember(session) { mutableStateListOf<NavKey>(AppPage.SEARCH, SettingsEntry()) }
            AnimatedPageHost(
                backStack = backStack,
                sessionId = session,
                entryDecorators = listOf(rememberViewModelStoreNavEntryDecorator()),
            ) { page, _ ->
                if (page is SettingsEntry) {
                    val viewModel = viewModel { SettingsFixture(session = session, onRelease = { cleared.add(it) }) }
                    Text("Settings for launch ${viewModel.session}")
                }
            }
        }
        compose.onNodeWithText("Settings for launch 1").assertIsDisplayed()
        compose.runOnIdle { launchId.intValue = 2 }
        compose.onNodeWithText("Settings for launch 2").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(1), cleared) }
    }

    @Test
    fun disablingBackPreviewKeepsPageUntilCommitAndRespectsCancellation() {
        lateinit var activity: ComponentActivity
        val backStack = mutableStateListOf<NavKey>(AppPage.SEARCH, SettingsEntry())
        val preferences = AnimationPreferences(
            manualTypes = AnimationType.entries.toSet() - setOf(AnimationType.BACK_PREVIEW, AnimationType.PAGE_TRANSITIONS),
        )
        compose.setContent {
            activity = LocalActivity.current as ComponentActivity
            CompositionLocalProvider(LocalAnimationPolicy provides preferences.resolve(null, false, false)) {
                AnimatedPageHost(backStack = backStack) { page, _ ->
                    Text(if (page is SettingsEntry) "Settings screen" else "Search screen")
                }
            }
        }
        compose.onNodeWithText("Settings screen").assertIsDisplayed()

        val event = BackEventCompat(touchX = 0f, touchY = 200f, progress = 0.6f, swipeEdge = BackEventCompat.EDGE_LEFT)
        compose.runOnIdle {
            activity.onBackPressedDispatcher.dispatchOnBackStarted(event)
            activity.onBackPressedDispatcher.dispatchOnBackProgressed(event)
        }
        compose.onNodeWithText("Search screen").assertDoesNotExist()
        compose.onNodeWithText("Settings screen").assertIsDisplayed()

        compose.runOnIdle { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.onNodeWithText("Settings screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, backStack.size) }

        compose.runOnIdle {
            activity.onBackPressedDispatcher.dispatchOnBackStarted(event)
            activity.onBackPressedDispatcher.dispatchOnBackProgressed(event)
            activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.onNodeWithText("Search screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(AppPage.SEARCH), backStack.toList()) }
    }

    private class SettingsFixture(
        val session: Int,
        private val onRelease: (Int) -> Unit,
    ) : ViewModel() {
        override fun onCleared() = onRelease(session)
    }
}
