package com.simad.global_search.feature.settings.presentation

import android.content.Context
import com.simad.global_search.R
import java.net.URI

internal data class SelectedFolder(
    val uri: String,
    val readable: Boolean,
    val position: Int,
) {
    private val tree = runCatching { URI(uri) }.getOrNull()
    private val document = tree?.path?.removePrefix("/tree/")?.takeIf { it.isNotBlank() && !it.startsWith("/") }
    private val storage = document
        ?.takeIf {
            tree?.authority == "com.android.externalstorage.documents" && ':' in it
        }?.substringBefore(':')
    private val path = document?.substringAfter(':')?.trimEnd('/')

    fun label(context: Context): String {
        if (storage == null) return document ?: context.getString(R.string.folder_number, position)
        if (storage == "primary" && !path.isNullOrEmpty()) return path
        val volume = if (storage == "primary") context.getString(R.string.folder_internal_storage) else storage
        return if (path.isNullOrEmpty()) volume else "$volume / $path"
    }

    fun covers(other: SelectedFolder): Boolean = readable && storage != null && storage == other.storage &&
        path != null && other.path != null && path != other.path &&
        (path.isEmpty() || other.path.startsWith("$path/"))
}

internal val SettingsUiState.selectedFolders: List<SelectedFolder>
    get() = preferences.folders.mapIndexed { index, uri ->
        SelectedFolder(uri, uri in device.permissions.readableFolders, index + 1)
    }
