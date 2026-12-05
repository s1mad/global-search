package com.simad.global_search.data.files

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal interface FolderPermissions {
    fun retain(folder: String): Boolean

    fun release(folder: String)

    fun readableFolders(): Set<String>
}

internal class AndroidFolderPermissions
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : FolderPermissions {
        override fun retain(folder: String): Boolean = try {
            context.contentResolver.takePersistableUriPermission(folder.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        } catch (_: SecurityException) {
            false
        }

        override fun release(folder: String) {
            try {
                context.contentResolver.releasePersistableUriPermission(folder.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
        }

        override fun readableFolders(): Set<String> = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
    }
