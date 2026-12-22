package com.simad.global_search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.feature.settings.presentation.ImportedAccessItem
import com.simad.global_search.feature.settings.presentation.ImportedAccessStatus
import com.simad.global_search.feature.settings.presentation.SettingsEditorState
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.presentation.importSummary
import com.simad.global_search.feature.settings.presentation.neededAccess
import com.simad.global_search.feature.settings.ui.SettingsNavigation
import com.simad.global_search.ui.theme.SearchTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsImportPageTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val original = SearchPreferences(palette = ThemePalette.BLUE, enabled = emptySet())
    private val actions = mutableListOf<SettingsSystemAction>()
    private val events = mutableListOf<SettingsEvent>()
    private val root = "content://com.android.externalstorage.documents/tree/primary%3A"

    private fun show(
        current: SearchPreferences,
        review: SettingsImport.Ready,
    ) {
        val editor = mutableStateOf(SettingsEditorState())
        val permissions = mutableStateOf(DevicePermissions())
        compose.setContent {
            SearchTheme(palette = current.palette) {
                SettingsNavigation(
                    state = SettingsUiState(preferences = current, device = DeviceData(permissions = permissions.value), editor = editor.value),
                    onEvent = {
                        events += it
                        editor.value = when (it) {
                            is SettingsEvent.ImportSettings -> {
                                SettingsEditorState(importAccess = review.neededAccess(DevicePermissions()))
                            }

                            SettingsEvent.DismissSettingsImport -> {
                                editor.value.copy(pendingImport = null)
                            }

                            else -> {
                                SettingsEditorState()
                            }
                        }
                    },
                    onSystemAction = { action ->
                        actions += action
                        if (action is SettingsSystemAction.SelectImportFolder) {
                            val access = requireNotNull(editor.value.importAccess)
                            val denied = ImportedAccessItem.Folder(action.uri) to ImportedAccessStatus.NotGranted
                            editor.value = editor.value.copy(importAccess = access.copy(statuses = access.statuses + denied))
                        }
                        if (action is SettingsSystemAction.GrantImportedSource && action.item.source == SearchSource.CONTACTS) {
                            permissions.value = permissions.value.copy(contacts = true)
                        }
                    },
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
    fun accessActionsAppearOnlyAfterApplying() {
        val folder = root + "Pictures"
        show(original, SettingsImport.Ready(original.copy(folders = listOf(folder)), emptyList()))
        val chooseFolder = context.getString(R.string.import_permission_choose, "Pictures")
        compose.onNodeWithContentDescription(chooseFolder).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_access_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.search_access_choose_folder)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_permission_not_granted)).assertIsDisplayed()
        compose.onNodeWithContentDescription(chooseFolder).performClick()
        assertEquals(List(2) { SettingsSystemAction.SelectImportFolder(folder) }, actions)
    }

    @Test
    fun alreadyEnabledSourceCanRequestMissingAccessWhenSettingsMatch() {
        val settings = original.copy(enabled = setOf(SearchSource.CONTACTS))
        show(settings, SettingsImport.Ready(settings))
        compose.onNodeWithText(context.getString(R.string.import_no_changes)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_import_replace)).performClick()
        compose.onNodeWithText(context.getString(R.string.import_access_title)).assertIsDisplayed()
        val button = compose.onNodeWithContentDescription(
            context.getString(R.string.import_permission_allow, context.getString(SearchSource.CONTACTS.title)),
        )
        button.performClick()
        button.assertDoesNotExist()
        val granted = context.getString(R.string.import_permission_granted)
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, granted)).assertIsDisplayed()
        compose.onNodeWithText(granted).assertDoesNotExist()
    }

    @Test
    fun aFullListAndInvalidAddressesNeverOfferThePicker() {
        val eight = (1..8).map { root + it }
        val state = SettingsUiState(original)
        val full = state.importSummary(context, SettingsImport.Ready(original.copy(folders = eight + (root + "Pictures")), eight))
        assertTrue(
            full.changes
                .single()
                .replacement
                .lines()
                .size == 8,
        )
        assertEquals(listOf(context.getString(R.string.import_folder_limit, "Pictures")), full.warnings)
        val invalid = state.importSummary(context, SettingsImport.Ready(original.copy(folders = listOf("file:///data")), emptyList()))
        assertTrue(invalid.changes.isEmpty())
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
    fun comparisonIncludesRequestedFoldersAndNestedDifferences() {
        val current = original.copy(folders = listOf(root + "Download"))
        val replacement = current.copy(
            folders = current.folders + (root + "Documents"),
            aliases = mapOf("example.app" to listOf("Mail")),
            calendarDisplay = current.calendarDisplay.copy(countdownHours = 3),
            animation = current.animation.copy(lowBattery = true),
            resultColumns = current.resultColumns.copy(contacts = 1),
        )
        val summary = SettingsUiState(current).importSummary(context, SettingsImport.Ready(replacement, current.folders))
        assertEquals(5, summary.changes.size)
        assertTrue(summary.warnings.isEmpty())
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
