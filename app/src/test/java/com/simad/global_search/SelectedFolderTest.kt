package com.simad.global_search

import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.presentation.selectedFolders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectedFolderTest {
    @Test
    fun onlyReadableAncestorsOnTheSameStorageCoverTheSelectedFolder() {
        val root = "content://com.android.externalstorage.documents/tree/"
        val uris = listOf(
            "${root}primary%3ADocs",
            "${root}primary%3ADocs%2FWork",
            "${root}primary%3ADoc",
            "${root}USB%3ADocs",
            "content://provider/tree/primary%3ADocs",
            "${root}primary%3A",
        )
        val folders = SettingsUiState(
            preferences = SearchPreferences(folders = uris),
            device = DeviceData(permissions = DevicePermissions(readableFolders = uris.dropLast(1).toSet())),
        ).selectedFolders
        assertTrue(folders[1].readable)
        assertFalse(folders.last().readable)
        assertEquals(listOf(uris.first()), folders.filter { it.covers(folders[1]) }.map { it.uri })
    }
}
