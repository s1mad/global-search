package com.simad.global_search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.feature.settings.presentation.SettingsEditorState
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.presentation.importSummary
import com.simad.global_search.feature.settings.ui.SettingsNavigation
import com.simad.global_search.ui.theme.SearchTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsImportPageTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val original = SearchPreferences(palette = ThemePalette.BLUE)
    private val actions = mutableListOf<SettingsSystemAction>()
    private val events = mutableListOf<SettingsEvent>()
    private val root = "content://com.android.externalstorage.documents/tree/primary%3A"

    private fun show(
        current: SearchPreferences,
        review: SettingsImport.Ready,
    ) {
        val editor = mutableStateOf(SettingsEditorState())
        compose.setContent {
            SearchTheme(palette = current.palette) {
                SettingsNavigation(
                    state = SettingsUiState(preferences = current, editor = editor.value),
                    onEvent = {
                        events += it
                        editor.value = if (it is SettingsEvent.SkipImportFolder) {
                            SettingsEditorState(pendingImport = review.copy(skippedFolders = review.skippedFolders + it.uri))
                        } else {
                            SettingsEditorState()
                        }
                    },
                    onSystemAction = { actions += it },
                    onDismiss = {},
                )
            }
        }
        compose.runOnIdle { editor.value = SettingsEditorState(pendingImport = review) }
        compose.onNodeWithText(context.getString(R.string.import_review)).assertIsDisplayed()
    }

    @Test
    fun showsEffectiveChangesAndAppliesOnlyOnRequest() {
        val replacement = original.copy(
            appearance = Appearance.DARK,
            palette = ThemePalette.GREEN,
            leftHanded = true,
            iconSize = 52,
            resultColumns = original.resultColumns.copy(files = 1),
            historyEnabled = false,
        )
        show(original, SettingsImport.Ready(replacement))
        val comparison = context.getString(R.string.import_comparison, context.getString(R.string.system), context.getString(R.string.dark))
        compose.onNodeWithText(comparison).assertIsDisplayed()
        assertTrue(events.isEmpty())
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_review)).assertDoesNotExist()
        assertEquals(listOf(SettingsEvent.ImportSettings(SettingsImport.Ready(replacement))), events)
    }

    @Test
    fun warnsAboutFolderChangesAndAllowsCancel() {
        val old = original.copy(folders = listOf(root + "Documents", root + "Download"))
        val replacement = original.copy(folders = listOf(root + "Download", root + "Pictures"))
        show(old, SettingsImport.Ready(replacement, listOf(root + "Download")))
        compose.onNodeWithText(context.getString(R.string.import_released, "Documents")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_review)).assertDoesNotExist()
        assertEquals(listOf(SettingsEvent.DismissSettingsImport), events)
    }

    @Test
    fun missingFolderCanBeSelectedEvenWhenEverythingElseMatches() {
        val folder = root + "Pictures"
        show(original, SettingsImport.Ready(original.copy(folders = listOf(folder)), emptyList()))
        compose.onNodeWithText(context.getString(R.string.import_no_changes)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.import_choose_folder)).performClick()
        assertEquals(listOf(SettingsSystemAction.SelectImportFolder(folder)), actions)
        assertTrue(events.isEmpty())
    }

    @Test
    fun skippingFolderDoesNotOpenPickerOrApplyImport() {
        val folder = root + "Pictures"
        show(original, SettingsImport.Ready(original.copy(folders = listOf(folder)), emptyList()))
        compose.onNodeWithText(context.getString(R.string.cancel)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.import_skip_folder)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_folder_skipped, "Pictures")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.import_choose_folder)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.alias_done)).assertIsDisplayed()
        assertTrue(actions.isEmpty())
        assertEquals(listOf(SettingsEvent.SkipImportFolder(folder)), events)
    }

    @Test
    fun selectedFolderShowsConfirmationAndImportCanStillBeCancelled() {
        val folder = root + "Pictures"
        show(original, SettingsImport.Ready(original.copy(folders = listOf(folder)), selectedFolders = setOf(folder)))
        compose.onNodeWithText(context.getString(R.string.import_folder_selected, "Pictures")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.import_choose_folder)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_review)).assertDoesNotExist()
        assertEquals(listOf(SettingsEvent.DismissSettingsImport), events)
    }

    @Test
    fun aFullListAndInvalidAddressesNeverOfferThePicker() {
        val eight = (1..8).map { root + it }
        val state = SettingsUiState(original)
        val full = state.importSummary(context, SettingsImport.Ready(original.copy(folders = eight + (root + "Pictures")), eight))
        assertTrue(full.folders.isEmpty())
        assertEquals(listOf(context.getString(R.string.import_folder_limit, "Pictures")), full.warnings)
        val invalid = state.importSummary(context, SettingsImport.Ready(original.copy(folders = listOf("file:///data")), emptyList()))
        assertTrue(invalid.folders.isEmpty())
        assertEquals(1, invalid.warnings.size)
    }

    @Test
    fun unchangedFileHasNoApplyAction() {
        show(original, SettingsImport.Ready(original))
        compose.onNodeWithText(context.getString(R.string.import_no_changes)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_review)).assertDoesNotExist()
        assertEquals(listOf(SettingsEvent.DismissSettingsImport), events)
    }

    @Test
    fun comparisonUsesOnlyAvailableFoldersAndShowsNestedDifferences() {
        val current = original.copy(folders = listOf(root + "Download"))
        val replacement = current.copy(
            folders = current.folders + (root + "Documents"),
            aliases = mapOf("example.app" to listOf("Mail")),
            calendarDisplay = current.calendarDisplay.copy(countdownHours = 3),
            animation = current.animation.copy(lowBattery = true),
            resultColumns = current.resultColumns.copy(contacts = 1),
        )
        val summary = SettingsUiState(current).importSummary(context, SettingsImport.Ready(replacement, current.folders))
        assertEquals(4, summary.changes.size)
        assertTrue(summary.warnings.isEmpty())
        assertEquals(root + "Documents", summary.folders.single().uri)
        assertTrue(summary.changes.all { it.current != it.replacement })
    }

    @Test
    fun distinguishesMatchingNamesAcrossProvidersAndCommaSeparatedAliases() {
        val current = original.copy(folders = listOf("content://first/tree/Documents"), aliases = mapOf("example.app" to listOf("a, b")))
        val replacement = original.copy(folders = listOf("content://second/tree/Documents"), aliases = mapOf("example.app" to listOf("a", "b")))
        val summary = SettingsUiState(current).importSummary(context, SettingsImport.Ready(replacement))
        assertEquals(2, summary.changes.size)
        assertTrue(summary.changes.all { it.current != it.replacement })
        assertEquals(listOf(context.getString(R.string.import_released, "Documents · first")), summary.warnings)
    }
}
