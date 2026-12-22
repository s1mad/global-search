package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAccessRoutingTest {
    @Test
    fun sourceToggleRequestsAccessOnlyWhenEnablingUnavailableSource() {
        val state = SettingsUiState()
        assertTrue(state.sourceChecked(SearchSource.CONTACTS))
        assertFalse(state.sourceAvailable(SearchSource.CONTACTS))
        assertEquals(
            SearchAccessRequest(SearchSource.CONTACTS, AccessPurpose.EnableSource),
            state.accessRequestFor(SettingsEvent.SourceEnabled(SearchSource.CONTACTS, true)),
        )
        assertNull(state.accessRequestFor(SettingsEvent.SourceEnabled(SearchSource.CONTACTS, false)))
        val granted = state.copy(device = DeviceData(permissions = DevicePermissions(contacts = true)))
        assertTrue(granted.sourceChecked(SearchSource.CONTACTS))
        assertNull(granted.accessRequestFor(SettingsEvent.SourceEnabled(SearchSource.CONTACTS, true)))
    }

    @Test
    fun calendarToggleShowsSavedChoiceAndRequestsAccessWhenEnabled() {
        val granted = SettingsUiState(device = DeviceData(permissions = DevicePermissions(calendar = true)))
        assertTrue(granted.calendarWidgetChecked)
        assertNull(granted.accessRequestFor(SettingsEvent.CalendarWidget(true)))
        val disabled = granted.copy(preferences = granted.preferences.copy(enabled = granted.preferences.enabled - SearchSource.CALENDAR))
        assertTrue(disabled.calendarWidgetChecked)
        assertEquals(
            SearchAccessRequest(SearchSource.CALENDAR, AccessPurpose.CalendarWidget),
            disabled.accessRequestFor(SettingsEvent.CalendarWidget(true)),
        )
        assertEquals(
            SearchAccessRequest(SearchSource.CALENDAR, AccessPurpose.CalendarWidget),
            SettingsUiState().accessRequestFor(SettingsEvent.CalendarWidget(true)),
        )
        assertNull(disabled.accessRequestFor(SettingsEvent.CalendarWidget(false)))
    }

    @Test
    fun fileContentsToggleShowsSavedChoiceAndRequestsAccessWhenEnabled() {
        val granted = SettingsUiState(
            preferences = SearchPreferences(fileAccessMode = FileAccessMode.SHARED_STORAGE, fileContents = true),
            device = DeviceData(permissions = DevicePermissions(sharedStorage = true)),
        )
        assertTrue(granted.usesSharedStorage)
        assertTrue(granted.fileContentsChecked)
        assertNull(granted.accessRequestFor(SettingsEvent.FileContents(true)))
        val disabled = granted.copy(preferences = granted.preferences.copy(enabled = granted.preferences.enabled - SearchSource.FILES))
        assertTrue(disabled.fileContentsChecked)
        assertEquals(
            SearchAccessRequest(SearchSource.FILES, AccessPurpose.FileContents),
            disabled.accessRequestFor(SettingsEvent.FileContents(true)),
        )
        assertEquals(
            SearchAccessRequest(SearchSource.FILES, AccessPurpose.FileContents),
            SettingsUiState().accessRequestFor(SettingsEvent.FileContents(true)),
        )
        assertNull(disabled.accessRequestFor(SettingsEvent.FileContents(false)))
        val withoutAccess = SettingsUiState()
        assertTrue(withoutAccess.fileContentsChecked)
        assertNull(withoutAccess.accessRequestFor(SettingsEvent.FileContents(false)))
        val changed = SettingsChanges.apply(withoutAccess.preferences, SettingsEvent.FileContents(false))
        assertFalse(withoutAccess.copy(preferences = changed).fileContentsChecked)
    }
}
