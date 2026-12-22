package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.platform.access.AccessAction
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.AccessStage
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.platform.access.accessDialogData
import com.simad.global_search.platform.access.completeAccess
import com.simad.global_search.platform.access.hideAccess
import com.simad.global_search.platform.access.initialAccessStage
import com.simad.global_search.platform.access.permissionFallback
import com.simad.global_search.platform.access.permissionGroupLabel
import com.simad.global_search.platform.access.qualifiesAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAccessPolicyTest {
    @Test
    fun appPermissionsOpenSettingsRegardlessOfContactsAccess() {
        val management = AccessStage.Accepted(AccessAction.Management, waitingForAnimation = false)
        assertEquals(management, initialAccessStage(AccessPurpose.ManageAppPermissions, granted = false))
        assertEquals(management, initialAccessStage(AccessPurpose.ManageAppPermissions, granted = true))
    }

    @Test
    fun calendarPermissionPromptsOnlyWhenMissing() {
        assertEquals(AccessStage.Prompt(), initialAccessStage(AccessPurpose.ManagePermission, granted = false))
        assertEquals(
            AccessStage.Accepted(AccessAction.Management, waitingForAnimation = false),
            initialAccessStage(AccessPurpose.ManagePermission, granted = true),
        )
    }

    @Test
    fun enablingRuntimeSourcesOffersPermissionUntilAndroidStopsPrompting() {
        for (source in listOf(SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.SMS)) {
            val request = SearchAccessRequest(source, AccessPurpose.EnableSource)
            assertEquals(AccessStage.Prompt(), initialAccessStage(request.purpose, granted = false))
            assertNull(initialAccessStage(request.purpose, granted = true))

            fun primaryAction(prompt: AccessStage.Prompt) = accessDialogData(
                request,
                message = prompt.message,
                settingsRequired = prompt.settingsRequired,
                folderAvailable = false,
                sharedAvailable = false,
                appSettingsAvailable = true,
                permissionGroup = null,
            ).actions.single { it.primary }.action

            assertEquals(AccessAction.Permission, primaryAction(AccessStage.Prompt()))
            assertNull(permissionFallback(denied = false, rationaleBeforeRequest = false, rationaleAfterRequest = false))
            assertNull(permissionFallback(denied = true, rationaleBeforeRequest = false, rationaleAfterRequest = true))
            assertNull(permissionFallback(denied = true, rationaleBeforeRequest = true, rationaleAfterRequest = true))
            assertNull(permissionFallback(denied = true, rationaleBeforeRequest = true, rationaleAfterRequest = false))
            val fallback = permissionFallback(denied = true, rationaleBeforeRequest = false, rationaleAfterRequest = false)
            assertEquals(AccessAction.AppSettings, primaryAction(requireNotNull(fallback)))
        }
    }

    @Test
    fun choosingAFileAccessModeOnlyOffersTheRequestedSystemScreen() {
        for ((purpose, expected) in listOf(
            AccessPurpose.AddFolder to AccessAction.Folder,
            AccessPurpose.SelectedFolders to AccessAction.Folder,
            AccessPurpose.SharedStorage to AccessAction.SharedSettings,
        )) {
            val data = accessDialogData(
                SearchAccessRequest(SearchSource.FILES, purpose),
                message = null,
                settingsRequired = false,
                folderAvailable = true,
                sharedAvailable = true,
                appSettingsAvailable = true,
                permissionGroup = null,
            )
            assertEquals(listOf(expected, AccessAction.Close), data.actions.map { it.action })
            assertEquals(expected, data.actions.single { it.primary }.action)
        }
    }

    @Test
    fun filePromptKeepsFolderFirstAndHideLast() {
        val data = accessDialogData(
            SearchAccessRequest(SearchSource.FILES, AccessPurpose.Search),
            message = null,
            settingsRequired = false,
            folderAvailable = true,
            sharedAvailable = true,
            appSettingsAvailable = false,
            permissionGroup = null,
        )
        assertEquals(listOf(AccessAction.Folder, AccessAction.SharedSettings, AccessAction.Hide, AccessAction.Close), data.actions.map { it.action })
        assertEquals(listOf(true, false, false, false), data.actions.map { it.primary })
        assertEquals(R.string.search_access_hide_hint, data.hideHint)
    }

    @Test
    fun hidingTheHomeCalendarWidgetKeepsCalendarSearchEnabled() {
        val request = SearchAccessRequest(SearchSource.CALENDAR, AccessPurpose.HomeCalendarWidget)
        val preferences = SearchPreferences()
        val data = accessDialogData(request, null, false, false, false, true, null)
        assertEquals(R.string.search_access_hide_widget, data.actions.single { it.action == AccessAction.Hide }.label)
        assertEquals(R.string.search_access_hide_widget_hint, data.hideHint)
        assertEquals(preferences.copy(calendarWidgetEnabled = false), hideAccess(request, preferences))
    }

    @Test
    fun selectedFoldersRequireReadableConfiguredFolderAndPreserveOtherPreferences() {
        val request = SearchAccessRequest(SearchSource.FILES, AccessPurpose.SelectedFolders)
        val preferences = SearchPreferences(folders = listOf("chosen"), fileAccessMode = FileAccessMode.SHARED_STORAGE)
        assertFalse(qualifiesAccess(request, DevicePermissions(readableFolders = setOf("other")), preferences))
        assertTrue(qualifiesAccess(request, DevicePermissions(readableFolders = setOf("chosen")), preferences))
        assertEquals(preferences.copy(fileAccessMode = FileAccessMode.FOLDERS), completeAccess(request, preferences))
    }

    @Test
    fun settingsHintsRejectRawPermissionGroupNamesAndKeepLocalizedLabels() {
        val undefined = "android.permission-group.UNDEFINED"
        assertNull(permissionGroupLabel(undefined, undefined))
        assertNull(permissionGroupLabel(undefined, "Undefined"))
        assertNull(permissionGroupLabel("vendor.group.example", "vendor.group.example"))
        for ((group, label) in listOf(
            "android.permission-group.CONTACTS" to "Контакты",
            "android.permission-group.CALENDAR" to "Calendar",
            "android.permission-group.SMS" to "СМС",
        )) {
            assertNull(permissionGroupLabel(group, " "))
            assertNull(permissionGroupLabel(group, group))
            assertNull(permissionGroupLabel(group, undefined))
            assertEquals(label, permissionGroupLabel(group, label))
        }
    }

    @Test
    fun deniedRuntimePermissionOffersSettingsAndHints() {
        val data = accessDialogData(
            SearchAccessRequest(SearchSource.CONTACTS, AccessPurpose.RecoverResult),
            message = null,
            settingsRequired = true,
            folderAvailable = false,
            sharedAvailable = false,
            appSettingsAvailable = true,
            permissionGroup = "Contacts",
        )
        assertEquals(listOf(AccessAction.AppSettings, AccessAction.Hide, AccessAction.Close), data.actions.map { it.action })
        assertTrue(data.settingsHint)
        assertEquals(R.string.search_access_hide_hint, data.hideHint)
    }
}
