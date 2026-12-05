package com.simad.global_search.data.preferences

import com.simad.global_search.core.settings.SearchPreferences

internal data class FolderSelection(
    val id: String,
    val uri: String,
    val effect: FolderSelectionEffect,
)

internal enum class FolderSelectionEffect {
    AddFolder,
    SelectFolders,
    EnableFiles,
    EnableContents,
}

internal interface FolderSelectionStore {
    fun pendingFolderSelection(): FolderSelection?

    suspend fun recordFolderSelection(selection: FolderSelection)

    suspend fun finishFolderSelection(transform: (SearchPreferences) -> SearchPreferences)
}
