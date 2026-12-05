package com.simad.global_search.data.files

internal sealed interface FolderSelectionState {
    val id: String

    data class Saving(override val id: String) : FolderSelectionState

    data class Finished(
        override val id: String,
        val error: FolderAccessError?,
    ) : FolderSelectionState
}
