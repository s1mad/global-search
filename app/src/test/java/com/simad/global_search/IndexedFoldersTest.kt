package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.files.FolderAccessError
import com.simad.global_search.data.files.FolderPermissions
import com.simad.global_search.data.files.FolderSelectionState
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.FolderSelection
import com.simad.global_search.data.preferences.FolderSelectionEffect
import com.simad.global_search.data.preferences.FolderSelectionStore
import com.simad.global_search.data.preferences.PreferencesRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IndexedFoldersTest {
    private val preferences = FakePreferences()
    private val permissions = TestFolderPermissions()
    private val store = TestFolderSelectionStore(preferences)

    @Test
    fun folderLimitIsCheckedBeforeAccessIsRetained() = runTest {
        val folders = indexedFolders()
        repeat(8) { index -> assertNull(select(folders, index.toString())) }
        assertEquals((0..7).map { "folder:$it" }, preferences.state.value.folders)
        assertEquals(
            preferences.state.value.folders
                .toSet(),
            permissions.grants,
        )

        assertEquals(FolderAccessError.LIMIT_REACHED, select(folders, "8"))
        assertNull(select(folders, "0"))
        assertEquals((0..7).map { "folder:$it" }, permissions.grantRequests)
        assertNull(store.pending)

        folders.remove("folder:0")
        assertNull(select(folders, "8"))
        assertEquals((1..8).map { "folder:$it" }, preferences.state.value.folders)
        assertEquals(
            preferences.state.value.folders
                .toSet(),
            permissions.grants,
        )
        assertEquals((0..8).map { "folder:$it" }, permissions.grantRequests)
    }

    @Test
    fun rejectedFolderAccessDoesNotChangePreferences() = runTest {
        val before = preferences.state.value
        permissions.denyAccess = true
        assertEquals(FolderAccessError.ACCESS_FAILED, select(indexedFolders(), "denied", FolderSelectionEffect.EnableContents))
        assertTrue(permissions.grants.isEmpty())
        assertEquals(before, preferences.state.value)
        assertNull(store.pending)
    }

    @Test
    fun anExistingFolderCanRegainItsRevokedGrant() = runTest {
        val folders = indexedFolders()
        assertNull(select(folders, "0"))
        preferences.update { it.copy(fileAccessMode = FileAccessMode.SHARED_STORAGE) }
        permissions.grants.clear()
        assertNull(select(folders, "0"))
        assertEquals(FileAccessMode.SHARED_STORAGE, preferences.state.value.fileAccessMode)
        assertEquals(listOf("folder:0", "folder:0"), permissions.grantRequests)
        assertEquals(setOf("folder:0"), permissions.grants)
        assertEquals(listOf("folder:0"), preferences.state.value.folders)
    }

    @Test
    fun selectionSurvivesReattachmentAndIgnoresAnotherSelectionWhileSaving() = runTest {
        preferences.update { it.copy(enabled = it.enabled - SearchSource.FILES, fileAccessMode = FileAccessMode.SHARED_STORAGE, fileContents = false) }
        val folders = indexedFolders()
        val request = FolderSelection("first", "folder:0", FolderSelectionEffect.EnableContents)
        val pause = CompletableDeferred<Unit>()
        store.beforeFinish = { pause.await() }

        folders.selectFolder(request)
        runCurrent()
        assertEquals(request, store.pending)
        assertEquals(FolderSelectionState.Saving("first"), folders.selection.value)
        assertEquals(setOf("folder:0"), permissions.grants)
        assertTrue(
            preferences.state.value.folders
                .isEmpty(),
        )
        folders.selectFolder(request)
        folders.selectFolder(request.copy(id = "second", uri = "folder:1"))
        pause.complete(Unit)
        runCurrent()

        assertEquals(FolderSelectionState.Finished("first", null), folders.selection.value)
        assertEquals(listOf("folder:0"), preferences.state.value.folders)
        assertEquals(FileAccessMode.FOLDERS, preferences.state.value.fileAccessMode)
        assertTrue(SearchSource.FILES in preferences.state.value.enabled)
        assertTrue(preferences.state.value.fileContents)
        assertNull(store.pending)
        folders.acknowledgeSelection("first")
        folders.selectFolder(request)
        runCurrent()
        assertNull(folders.selection.value)
        assertEquals(listOf("folder:0"), permissions.grantRequests)
    }

    @Test
    fun recoveryAfterRetainingAccessDoesNotTakeTheGrantAgain() = runTest {
        preferences.update { it.copy(fileAccessMode = FileAccessMode.SHARED_STORAGE) }
        val request = FolderSelection("interrupted", "folder:0", FolderSelectionEffect.SelectFolders)
        store.pending = request
        permissions.grants.add(request.uri)

        val recovered = indexedFolders()
        runCurrent()

        assertEquals(FolderSelectionState.Finished(request.id, null), recovered.selection.value)
        assertTrue(permissions.grantRequests.isEmpty())
        assertEquals(listOf(request.uri), preferences.state.value.folders)
        assertEquals(FileAccessMode.FOLDERS, preferences.state.value.fileAccessMode)
        assertNull(store.pending)
    }

    @Test
    fun recoveryWithoutReadAccessLeavesSettingsUnchanged() = runTest {
        val before = preferences.state.value
        val request = FolderSelection("interrupted", "folder:0", FolderSelectionEffect.EnableFiles)
        store.pending = request
        permissions.denyAccess = true

        val recovered = indexedFolders()
        runCurrent()

        assertEquals(FolderSelectionState.Finished(request.id, FolderAccessError.ACCESS_FAILED), recovered.selection.value)
        assertEquals(before, preferences.state.value)
        assertNull(store.pending)
    }

    @Test
    fun addingFolderFromSettingsPreservesModeAndSourceSwitch() = runTest {
        preferences.update { it.copy(enabled = it.enabled - SearchSource.FILES, fileAccessMode = FileAccessMode.SHARED_STORAGE) }
        val before = preferences.state.value
        assertNull(select(indexedFolders(), "0"))
        assertEquals(before.copy(folders = listOf("folder:0")), preferences.state.value)
    }

    private fun TestScope.indexedFolders() = IndexedFolders(
        preferences,
        permissions,
        store,
        backgroundScope,
        StandardTestDispatcher(testScheduler),
    )

    private fun TestScope.select(
        folders: IndexedFolders,
        name: String,
        effect: FolderSelectionEffect = FolderSelectionEffect.AddFolder,
    ): FolderAccessError? {
        val request = FolderSelection(
            java.util.UUID
                .randomUUID()
                .toString(),
            "folder:$name",
            effect,
        )
        folders.selectFolder(request)
        runCurrent()
        val finished = folders.selection.value as FolderSelectionState.Finished
        assertEquals(request.id, finished.id)
        folders.acknowledgeSelection(request.id)
        return finished.error
    }
}

internal class TestFolderPermissions : FolderPermissions {
    val grants = mutableSetOf<String>()
    val grantRequests = mutableListOf<String>()
    var deniedFolder: String? = null
    var denyAccess = false

    override fun retain(folder: String): Boolean {
        grantRequests.add(folder)
        if (denyAccess || deniedFolder == folder) return false
        grants.add(folder)
        return true
    }

    override fun release(folder: String) {
        grants.remove(folder)
    }

    override fun readableFolders(): Set<String> = grants.toSet()
}

internal class TestFolderSelectionStore(private val preferences: PreferencesRepository) : FolderSelectionStore {
    var pending: FolderSelection? = null
    var beforeFinish: suspend () -> Unit = {}

    override fun pendingFolderSelection(): FolderSelection? = pending

    override suspend fun recordFolderSelection(selection: FolderSelection) {
        pending = selection
    }

    override suspend fun finishFolderSelection(transform: (SearchPreferences) -> SearchPreferences) {
        beforeFinish()
        preferences.update(transform)
        pending = null
    }
}
