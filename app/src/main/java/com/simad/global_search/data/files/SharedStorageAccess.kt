package com.simad.global_search.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.core.content.FileProvider
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.preferences.PreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.FileNotFoundException

internal object SharedStorageAccess {
    val supported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun settingsIntents(context: Context): List<Intent> = if (supported) {
        listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
    } else {
        emptyList()
    }

    fun canRequest(context: Context): Boolean = offersSharedStorage(Build.VERSION.SDK_INT, settingsIntents(context).any { it.resolveActivity(context.packageManager) != null })

    fun granted(): Boolean = supported && Environment.isExternalStorageManager()

    @Suppress("DEPRECATION")
    fun root(): File = Environment.getExternalStorageDirectory().canonicalFile

    fun includes(
        root: File,
        file: File,
    ): Boolean {
        val relativePath = file.toPath()
        if (file == root || !relativePath.startsWith(root.toPath())) return false
        val relative = root.toPath().relativize(relativePath)
        return relative.nameCount < 2 || !relative.getName(0).toString().equals("Android", ignoreCase = true) ||
            relative.getName(1).toString().lowercase() !in setOf("data", "obb")
    }

    fun uriFor(
        context: Context,
        path: String,
    ): Uri {
        if (!canRead(context)) throw SecurityException("Shared storage access is disabled")
        val file = File(path).canonicalFile
        if (!includes(root(), file) || !file.isFile || !file.canRead()) {
            throw IllegalArgumentException("File is unavailable")
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.shared-files", file)
    }

    fun canRead(context: Context): Boolean {
        if (!granted()) return false
        val settings = EntryPointAccessors
            .fromApplication(context, SharedFilePreferences::class.java)
            .preferences()
            .state.value
        return settings.fileAccessMode == FileAccessMode.SHARED_STORAGE && SearchSource.FILES in settings.enabled
    }
}

internal fun offersSharedStorage(
    sdk: Int,
    hasSettingsScreen: Boolean,
): Boolean = sdk >= Build.VERSION_CODES.R && hasSettingsScreen

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface SharedFilePreferences {
    fun preferences(): PreferencesRepository
}

class SharedFilesProvider : FileProvider(R.xml.shared_files_paths) {
    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        if (mode != "r" || context?.let(SharedStorageAccess::canRead) != true) {
            throw FileNotFoundException("Shared storage access is disabled")
        }
        return super.openFile(uri, mode) ?: throw FileNotFoundException("File is unavailable")
    }
}
