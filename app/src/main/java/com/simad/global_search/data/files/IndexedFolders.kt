package com.simad.global_search.data.files

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.preferences.FolderSelection
import com.simad.global_search.data.preferences.FolderSelectionEffect
import com.simad.global_search.data.preferences.FolderSelectionStore
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class FolderAccessError {
    LIMIT_REACHED,
    ACCESS_FAILED,
}

internal const val MAX_INDEXED_FOLDERS = 8

@Singleton
class IndexedFolders
    @Inject
    internal constructor(
        private val preferences: PreferencesRepository,
        private val permissions: FolderPermissions,
        private val selectionStore: FolderSelectionStore,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        private val changes = Mutex()
        private val _selection = MutableStateFlow<FolderSelectionState?>(null)
        internal val selection = _selection.asStateFlow()
        private var lastSelectionId: String? = null

        init {
            selectionStore.pendingFolderSelection()?.let {
                startSelection(it, restored = true)
            }
        }

        @Synchronized
        internal fun selectFolder(selection: FolderSelection): Boolean {
            val active = _selection.value
            if (active != null) return active.id == selection.id
            if (selection.id == lastSelectionId) return false
            startSelection(selection, restored = false)
            return true
        }

        @Synchronized
        internal fun acknowledgeSelection(id: String) {
            val finished = _selection.value as? FolderSelectionState.Finished ?: return
            if (finished.id == id) _selection.value = null
        }

        private fun startSelection(
            request: FolderSelection,
            restored: Boolean,
        ) {
            lastSelectionId = request.id
            _selection.value = FolderSelectionState.Saving(request.id)
            scope.launch(dispatcher) {
                val error = changes.withLock {
                    if (!restored) selectionStore.recordFolderSelection(request)
                    val folder = request.uri
                    val current = preferences.state.value.folders
                    val failure = when {
                        folder !in current && current.size >= MAX_INDEXED_FOLDERS -> FolderAccessError.LIMIT_REACHED
                        folder in permissions.readableFolders() || permissions.retain(folder) -> null
                        else -> FolderAccessError.ACCESS_FAILED
                    }
                    selectionStore.finishFolderSelection { settings ->
                        if (failure == null) settings.withFolder(request) else settings
                    }
                    failure
                }
                _selection.value = FolderSelectionState.Finished(request.id, error)
            }
        }

        private fun SearchPreferences.withFolder(request: FolderSelection): SearchPreferences {
            val added = copy(folders = (folders + request.uri).distinct())
            return when (request.effect) {
                FolderSelectionEffect.AddFolder -> added

                FolderSelectionEffect.SelectFolders -> added.copy(fileAccessMode = FileAccessMode.FOLDERS)

                FolderSelectionEffect.EnableFiles -> added.copy(fileAccessMode = FileAccessMode.FOLDERS, enabled = enabled + SearchSource.FILES)

                FolderSelectionEffect.EnableContents -> added.copy(
                    fileAccessMode = FileAccessMode.FOLDERS,
                    enabled = enabled + SearchSource.FILES,
                    fileContents = true,
                )
            }
        }

        suspend fun remove(folder: String) = withContext(dispatcher) {
            changes.withLock {
                if (folder in preferences.state.value.folders) {
                    preferences.update { it.copy(folders = it.folders - folder) }
                    permissions.release(folder)
                }
            }
        }

        private fun availableFolders(
            imported: SearchPreferences,
            granted: Set<String>,
        ): List<String> = imported.folders
            .distinct()
            .filter { it in granted }
            .take(MAX_INDEXED_FOLDERS)

        internal suspend fun previewFolders(imported: SearchPreferences): List<String> = withContext(dispatcher) {
            changes.withLock { availableFolders(imported, permissions.readableFolders()) }
        }

        internal suspend fun restoreSettings(
            imported: SearchPreferences,
            reviewedFolders: List<String>,
        ): Boolean = withContext(dispatcher) {
            changes.withLock {
                val available = availableFolders(imported, permissions.readableFolders())
                if (reviewedFolders != available) return@withLock false
                val previous = preferences.state.value.folders
                preferences.update { imported.copy(folders = available) }
                (previous.toSet() - available.toSet()).forEach(permissions::release)
                true
            }
        }

        internal suspend fun grantImportedFolder(folder: String): Boolean = withContext(dispatcher) {
            changes.withLock {
                val current = preferences.state.value.folders
                if (folder !in current && current.size >= MAX_INDEXED_FOLDERS) return@withLock false
                if (folder !in permissions.readableFolders() && !permissions.retain(folder)) return@withLock false
                preferences.update { it.copy(folders = (it.folders + folder).distinct()) }
                true
            }
        }
    }
