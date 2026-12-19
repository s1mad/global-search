package com.simad.global_search

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.files.AndroidFolderPermissions
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.data.preferences.PreferencesStore
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.data.preferences.SettingsTransfer
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Clock
import java.util.UUID

class SettingsImportReviewTest {
    @Test
    fun appliesOnlyAnImportWithTheCurrentFormatAfterConfirmation() = runBlocking {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "settings-import-review-${UUID.randomUUID()}"
        val storage = target.getSharedPreferences(name, Context.MODE_PRIVATE)
        val context = object : ContextWrapper(target) {
            override fun getSharedPreferences(
                name: String,
                mode: Int,
            ) = storage
        }
        val previous = SearchPreferences(palette = ThemePalette.BLUE)
        val imported = previous.copy(palette = ThemePalette.GREEN, aliases = mapOf("example.app" to listOf("Work")))
        val original = PreferencesCodec.encodeSettings(previous)
        assertTrue(storage.edit().putString("data", original).commit())
        val file = File.createTempFile("settings-import-review", ".json", target.cacheDir)
        file.writeText(PreferencesCodec.encodeSettings(imported))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var model: SettingsViewModel? = null
        try {
            val preferences = PreferencesStore(context, Clock.systemUTC(), scope, Dispatchers.IO)
            val device = object : DeviceDataRepository {
                override val state = MutableStateFlow(DeviceData())

                override suspend fun refreshAccess() = Unit

                override suspend fun refreshFiles() = Unit
            }
            val folders = IndexedFolders(preferences, AndroidFolderPermissions(target), preferences, scope, Dispatchers.IO)
            val viewModel = withContext(Dispatchers.Main) {
                SettingsViewModel(
                    preferences,
                    device,
                    folders,
                    SettingsTransfer(target, Dispatchers.IO),
                    WebsiteArtwork { MutableStateFlow(emptyMap()) },
                )
            }
            model = viewModel
            val uri = Uri.fromFile(file)
            val exported = file.readText()
            val previousFormat = JSONObject(exported).put("schemaVersion", 1)
            val incomplete = JSONObject(exported).apply { getJSONObject("calendarDisplay").remove("countdownHours") }
            assertTrue(file.delete())
            viewModel.reviewSettingsImport(uri)
            withTimeout(5000) { viewModel.uiState.first { it.editor.pendingImport == SettingsImport.Unavailable } }
            assertEquals(previous, preferences.state.value)
            assertEquals(original, storage.getString("data", null))
            for ((invalid, expected) in listOf(previousFormat to SettingsImport.UnsupportedSchema, incomplete to SettingsImport.Invalid)) {
                file.writeText(invalid.toString())
                viewModel.reviewSettingsImport(uri)
                withTimeout(5000) { viewModel.uiState.first { it.editor.pendingImport == expected } }
                assertEquals(previous, preferences.state.value)
                assertEquals(original, storage.getString("data", null))
            }

            file.writeText(exported)
            viewModel.reviewSettingsImport(uri)
            withTimeout(5000) { viewModel.uiState.first { it.editor.pendingImport == SettingsImport.Ready(imported) } }
            assertEquals(previous, preferences.state.value)
            assertEquals(original, storage.getString("data", null))

            withContext(Dispatchers.Main) { viewModel.onEvent(SettingsEvent.DismissSettingsImport) }
            assertNull(withTimeout(5000) { viewModel.uiState.first { it.editor.pendingImport == null } }.editor.pendingImport)
            assertEquals(previous, preferences.state.value)
            assertEquals(original, storage.getString("data", null))

            viewModel.reviewSettingsImport(uri)
            val reviewed = withTimeout(5000) { viewModel.uiState.first { it.editor.pendingImport != null } }.editor.pendingImport!!
            assertEquals(SettingsImport.Ready(imported), reviewed)
            withContext(Dispatchers.Main) { viewModel.onEvent(SettingsEvent.ImportSettings((reviewed as SettingsImport.Ready).settings)) }
            withTimeout(5000) {
                while (preferences.state.value != imported || PreferencesCodec.decodeSettings(storage.getString("data", null)) != imported) {
                    delay(10)
                }
            }
        } finally {
            model?.viewModelScope?.cancel()
            scope.coroutineContext[Job]!!.cancelAndJoin()
            file.delete()
            target.deleteSharedPreferences(name)
        }
    }
}
