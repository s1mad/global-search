package com.simad.global_search

import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.LaunchRecord
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.core.settings.Usage
import com.simad.global_search.data.calendar.DeviceCalendar
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.SearchActivityHistory
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.data.preferences.SettingsTransfer
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val preferences = FakePreferences()
    private val device = FakeDeviceData()
    private val permissions = TestFolderPermissions()
    private lateinit var model: SettingsViewModel

    private fun TestScope.start(): SettingsViewModel {
        model = SettingsViewModel(
            preferences = preferences,
            device = device,
            folders = indexedFolders(),
            transfer = SettingsTransfer({ null }, { null }, StandardTestDispatcher(testScheduler)),
            websiteArtwork = WebsiteArtwork { MutableStateFlow(emptyMap()) },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        runCurrent()
        return model
    }

    private fun TestScope.indexedFolders() = IndexedFolders(
        preferences,
        permissions,
        TestFolderSelectionStore(preferences),
        backgroundScope,
        StandardTestDispatcher(testScheduler),
    )

    @After
    fun clear() {
        if (::model.isInitialized) model.viewModelScope.cancel()
    }

    @Test
    fun iconPreviewRemainsADraftUntilCommittedAndResetPreservesTheTheme() = runTest {
        val model = start()
        model.onEvent(SettingsEvent.PreviewIconSize(72f))
        model.onEvent(SettingsEvent.PreviewIconCornerRadius(20f))
        model.onEvent(SettingsEvent.Theme(Appearance.DARK))
        runCurrent()
        assertEquals(
            60,
            preferences.state.value.iconSize,
        )
        assertEquals(
            72f,
            model.uiState.value.iconSize,
        )
        assertEquals(
            20f,
            model.uiState.value.iconCornerRadius,
        )
        model.onEvent(SettingsEvent.CommitIconSize)
        model.onEvent(SettingsEvent.CommitIconCornerRadius)
        runCurrent()
        assertEquals(
            72,
            preferences.state.value.iconSize,
        )
        assertEquals(
            20f,
            preferences.state.value.iconCornerRadius,
        )
        assertNull(model.uiState.value.editor.iconSize)
        model.onEvent(SettingsEvent.ResetIcons)
        runCurrent()
        assertEquals(
            60f,
            model.uiState.value.iconSize,
        )
        assertEquals(
            16.8f,
            model.uiState.value.iconCornerRadius,
        )
        assertEquals(
            Appearance.DARK,
            preferences.state.value.appearance,
        )
    }

    @Test
    fun onlyValidServicesCanBeSavedAndDeleted() = runTest {
        val model = start()
        val invalid = SearchService(id = "custom", title = "Custom", destination = SearchServiceDestination.Url("ftp://example.com/{query}"))
        model.onEvent(SettingsEvent.SaveService(invalid))
        runCurrent()
        assertTrue(
            preferences.state.value.searchServices
                .none { it.id == invalid.id },
        )

        val valid = invalid.copy(destination = SearchServiceDestination.Url("http://example.com/search?q={query}"), enabled = true)
        model.onEvent(SettingsEvent.SaveService(valid))
        model.onEvent(SettingsEvent.Opened)
        runCurrent()
        assertTrue(valid in model.uiState.value.preferences.searchServices)

        model.onEvent(SettingsEvent.RemoveService(valid.id))
        runCurrent()
        assertTrue(
            preferences.state.value.searchServices
                .none { it.id == valid.id },
        )
    }

    @Test
    fun calendarSelectionUsesVisibleCalendarsAndCanReturnToAllCalendars() = runTest {
        device.state.value = device.state.value.copy(
            calendars = listOf(
                DeviceCalendar(
                    1,
                    "Google",
                    "g",
                    0,
                ),
                DeviceCalendar(
                    2,
                    "Outlook",
                    "o",
                    0,
                ),
            ),
        )
        val model = start()
        model.onEvent(
            SettingsEvent.CalendarEnabled(
                1,
                false,
            ),
        )
        runCurrent()
        assertEquals(
            setOf(2L),
            model.uiState.value.preferences.calendarIds,
        )
        model.onEvent(SettingsEvent.AllCalendars(true))
        runCurrent()
        assertNull(model.uiState.value.preferences.calendarIds)
        model.onEvent(SettingsEvent.AllCalendars(false))
        runCurrent()
        assertEquals(
            setOf(
                1L,
                2L,
            ),
            model.uiState.value.preferences.calendarIds,
        )
    }

    @Test
    fun historyAndRankingChangeIndependentlyAndClearingKeepsSettings() = runTest {
        val model = start()
        val activity = SearchActivityHistory(
            history = listOf(LaunchRecord("app", "Camera", "cam", 1)),
            usage = mapOf("app" to Usage(count = 3, lastLaunch = 1)),
        )
        preferences.activity.value = activity
        val initial = preferences.state.value
        model.onEvent(SettingsEvent.History(false))
        assertEquals(initial.copy(historyEnabled = false), preferences.state.value)
        model.onEvent(SettingsEvent.UsageRanking(false))
        val disabled = initial.copy(historyEnabled = false, usageRanking = false)
        assertEquals(disabled, preferences.state.value)
        assertEquals(activity, preferences.activity.value)

        model.onEvent(SettingsEvent.ClearActivity)
        assertEquals(SearchActivityHistory(), preferences.activity.value)
        assertEquals(disabled, preferences.state.value)
    }

    @Test
    fun importingSettingsKeepsSearchHistoryAndDoesNotAcquireUnapprovedFolders() = runTest {
        val history = SearchActivityHistory(history = listOf(LaunchRecord("app", "Camera", "cam", 1)))
        preferences.activity.value = history
        permissions.grants.addAll(listOf("folder:previous", "folder:allowed"))
        preferences.update { it.copy(palette = ThemePalette.BLUE, folders = listOf("folder:previous")) }
        val model = start()
        val previous = preferences.state.value
        val imported = previous.copy(
            palette = ThemePalette.GREEN,
            aliases = mapOf("example.app" to listOf("Work")),
            folders = listOf("folder:allowed", "folder:foreign"),
        )
        permissions.grants += "folder:foreign"
        val initial = SettingsImport.Ready(imported)
        model.reviewSettingsImport(initial)
        permissions.grants -= "folder:foreign"
        model.onEvent(SettingsEvent.ImportSettings(initial))
        runCurrent()
        assertEquals(previous, preferences.state.value)
        val revised = initial.copy(availableFolders = listOf("folder:allowed"), revision = 1)
        assertEquals(revised, model.uiState.value.editor.pendingImport)
        model.onEvent(SettingsEvent.ImportSettings(initial))
        runCurrent()
        assertEquals(previous, preferences.state.value)
        model.onEvent(SettingsEvent.ImportSettings(revised))
        runCurrent()
        assertEquals(imported.copy(folders = listOf("folder:allowed")), preferences.state.value)
        assertEquals(history, preferences.activity.value)
        assertEquals(setOf("folder:allowed"), permissions.grants)
        assertTrue(permissions.grantRequests.isEmpty())
        assertEquals(true, model.uiState.value.editor.importNeedsFolderAccess)
    }

    @Test
    fun pickerCancellationMismatchAndLeavingTheReviewKeepExistingPermissions() = runTest {
        val model = start()
        val before = preferences.state.value
        val review = SettingsImport.Ready(before.copy(folders = listOf("folder:one", "folder:two")), emptyList())
        model.reviewSettingsImport(review)
        model.reviewImportFolder("folder:one", null)
        model.reviewImportFolder("folder:foreign", "folder:foreign")
        runCurrent()
        assertEquals(review, model.uiState.value.editor.pendingImport)
        model.reviewImportFolder("folder:one", "folder:two")
        runCurrent()
        assertEquals(review.copy(mismatchedFolder = "folder:one"), model.uiState.value.editor.pendingImport)
        model.reviewImportFolder("folder:one", "folder:one")
        model.onEvent(SettingsEvent.DismissSettingsImport)
        model.reviewImportFolder("folder:two", "folder:two")
        runCurrent()
        assertNull(model.uiState.value.editor.pendingImport)
        assertTrue(permissions.grantRequests.isEmpty())
        assertEquals(before, preferences.state.value)
    }

    @Test
    fun onlyExplicitlySelectedFoldersAreRetainedWhenApplying() = runTest {
        val model = start()
        permissions.grants += "folder:old"
        val before = preferences.state.value
        val imported = before.copy(folders = listOf("folder:new", "folder:old", "folder:skipped"))
        model.reviewSettingsImport(SettingsImport.Ready(imported))
        model.reviewImportFolder("folder:new", "folder:new")
        runCurrent()
        val review = model.uiState.value.editor.pendingImport as SettingsImport.Ready
        assertEquals(listOf("folder:new", "folder:old"), review.availableFolders)
        assertTrue(permissions.grantRequests.isEmpty())
        assertEquals(before, preferences.state.value)
        model.onEvent(SettingsEvent.ImportSettings(review))
        runCurrent()
        assertEquals(listOf("folder:new"), permissions.grantRequests)
        assertEquals(imported.copy(folders = review.availableFolders), preferences.state.value)
    }

    @Test
    fun skippedFolderStaysExcludedIfAccessChangesBeforeApplying() = runTest {
        val model = start()
        val before = preferences.state.value
        val folder = "folder:skipped"
        val imported = before.copy(palette = ThemePalette.GREEN, folders = listOf(folder))
        model.reviewSettingsImport(SettingsImport.Ready(imported))
        model.onEvent(SettingsEvent.SkipImportFolder(folder))
        model.reviewImportFolder(folder, folder)
        runCurrent()
        val review = model.uiState.value.editor.pendingImport as SettingsImport.Ready
        assertEquals(setOf(folder), review.skippedFolders)
        assertTrue(review.availableFolders.isEmpty())
        assertEquals(before, preferences.state.value)
        assertTrue(permissions.grantRequests.isEmpty())
        permissions.grants += folder
        model.onEvent(SettingsEvent.ImportSettings(review))
        runCurrent()
        assertEquals(imported.copy(folders = emptyList()), preferences.state.value)
        assertTrue(permissions.grantRequests.isEmpty())
        assertEquals(false, model.uiState.value.editor.importNeedsFolderAccess)
    }

    @Test
    fun failedGrantRollsBackEarlierGrantsAndRequiresAnotherReview() = runTest {
        val model = start()
        val before = preferences.state.value
        val imported = before.copy(folders = listOf("folder:first", "folder:denied"))
        model.reviewSettingsImport(SettingsImport.Ready(imported))
        imported.folders.forEach { model.reviewImportFolder(it, it) }
        runCurrent()
        val review = model.uiState.value.editor.pendingImport as SettingsImport.Ready
        permissions.deniedFolder = "folder:denied"
        model.onEvent(SettingsEvent.ImportSettings(review))
        runCurrent()
        assertEquals(before, preferences.state.value)
        assertEquals(imported.folders, permissions.grantRequests)
        assertTrue(permissions.grants.isEmpty())
        assertEquals(SettingsImport.Ready(imported, emptyList(), revision = 1), model.uiState.value.editor.pendingImport)
    }
}
