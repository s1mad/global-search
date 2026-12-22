package com.simad.global_search.data.preferences

import android.content.Context
import android.net.Uri
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

class SettingsTransfer internal constructor(
    private val openInput: (Uri) -> InputStream?,
    private val openOutput: (Uri) -> OutputStream?,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ) : this(
        context.contentResolver::openInputStream,
        { context.contentResolver.openOutputStream(it, "wt") },
        dispatcher,
    )

    internal suspend fun read(source: Uri): SettingsImport = withContext(dispatcher) {
        try {
            val input = openInput(source) ?: return@withContext SettingsImport.Unavailable
            input.bufferedReader().use { PreferencesCodec.decodeImportedSettings(it.readText()) }
        } catch (_: IOException) {
            SettingsImport.Unavailable
        } catch (_: SecurityException) {
            SettingsImport.Unavailable
        }
    }

    internal suspend fun write(
        destination: Uri,
        preferences: SearchPreferences,
    ): Boolean = withContext(dispatcher) {
        try {
            val output = openOutput(destination) ?: return@withContext false
            output.bufferedWriter().use { it.write(PreferencesCodec.encodeSettings(preferences)) }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

sealed interface SettingsImport {
    data class Ready(
        val settings: SearchPreferences,
        val availableFolders: List<String> = settings.folders,
        val revision: Int = 0,
        val selectedFolders: Set<String> = emptySet(),
        val mismatchedFolder: String? = null,
        val skippedFolders: Set<String> = emptySet(),
    ) : SettingsImport {
        internal val eligibleSettings: SearchPreferences
            get() = if (skippedFolders.isEmpty()) settings else settings.copy(folders = settings.folders - skippedFolders)
    }

    data object Unavailable : SettingsImport

    data object Invalid : SettingsImport

    data object UnsupportedSchema : SettingsImport
}
