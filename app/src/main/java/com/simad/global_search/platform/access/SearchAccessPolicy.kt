package com.simad.global_search.platform.access

import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.canSearch

internal data class AccessDialogAction(
    val action: AccessAction,
    val label: Int,
    val primary: Boolean = false,
)

internal data class AccessDialogData(
    val source: SearchSource,
    val text: Int,
    val actions: List<AccessDialogAction>,
    val settingsHint: Boolean,
    val hideHint: Int?,
    val permissionGroup: String?,
)

internal fun initialAccessStage(
    purpose: AccessPurpose,
    granted: Boolean,
): AccessStage? = when {
    purpose == AccessPurpose.ImportPermission && !granted -> {
        AccessStage.Accepted(AccessAction.Permission, waitingForAnimation = false)
    }

    purpose == AccessPurpose.ManageAppPermissions || (purpose == AccessPurpose.ManagePermission && granted) -> {
        AccessStage.Accepted(AccessAction.Management, waitingForAnimation = false)
    }

    purpose == AccessPurpose.AddFolder || purpose == AccessPurpose.RecoverResult || !granted -> {
        AccessStage.Prompt()
    }

    else -> {
        null
    }
}

internal fun permissionFallback(
    denied: Boolean,
    rationaleBeforeRequest: Boolean,
    rationaleAfterRequest: Boolean,
): AccessStage.Prompt? = if (denied && !rationaleBeforeRequest && !rationaleAfterRequest) {
    AccessStage.Prompt(settingsRequired = true)
} else {
    null
}

internal fun permissionGroupLabel(
    group: String,
    label: String,
): String? = label.trim().takeUnless {
    group == "android.permission-group.UNDEFINED" || it.isEmpty() || it == group || it.startsWith("android.permission-group.")
}

internal fun accessDialogData(
    request: SearchAccessRequest,
    message: Int?,
    settingsRequired: Boolean,
    folderAvailable: Boolean,
    sharedAvailable: Boolean,
    appSettingsAvailable: Boolean,
    permissionGroup: String?,
): AccessDialogData {
    val homeWidget = request.purpose == AccessPurpose.HomeCalendarWidget
    val canHide = homeWidget || request.purpose == AccessPurpose.Search || request.purpose == AccessPurpose.RecoverResult
    val text = message ?: when (request.source) {
        SearchSource.CALENDAR -> R.string.search_access_calendar_help

        SearchSource.CONTACTS -> R.string.search_access_contacts_help

        SearchSource.SMS -> R.string.search_access_sms_help

        else -> when (request.purpose) {
            AccessPurpose.SharedStorage -> R.string.search_access_storage_help
            AccessPurpose.AddFolder, AccessPurpose.SelectedFolders -> R.string.search_access_folder_help
            else -> R.string.search_access_files_help
        }
    }
    val actions = buildList {
        if (message == R.string.search_access_folder_unavailable && folderAvailable) {
            add(AccessDialogAction(AccessAction.Folder, R.string.search_access_choose_folder, primary = true))
        } else if (message == null) {
            if (request.source == SearchSource.FILES) {
                if (request.purpose != AccessPurpose.SharedStorage && folderAvailable) {
                    add(AccessDialogAction(AccessAction.Folder, R.string.search_access_choose_folder, primary = true))
                }
                if (request.purpose !in setOf(AccessPurpose.AddFolder, AccessPurpose.SelectedFolders) && sharedAvailable) {
                    add(AccessDialogAction(AccessAction.SharedSettings, R.string.file_access_shared, primary = isEmpty()))
                }
            } else if (settingsRequired) {
                if (appSettingsAvailable) add(AccessDialogAction(AccessAction.AppSettings, R.string.search_access_open_settings, primary = true))
            } else {
                add(AccessDialogAction(AccessAction.Permission, R.string.search_access_allow, primary = true))
            }
            if (canHide) {
                val label = if (homeWidget) R.string.search_access_hide_widget else R.string.search_access_hide
                add(AccessDialogAction(AccessAction.Hide, label))
            }
        }
        add(AccessDialogAction(AccessAction.Close, R.string.close_help))
    }
    val hideHint = when {
        !canHide || message != null -> null
        homeWidget -> R.string.search_access_hide_widget_hint
        else -> R.string.search_access_hide_hint
    }
    return AccessDialogData(request.source, text, actions, settingsRequired && message == null, hideHint, permissionGroup)
}

internal fun qualifiesAccess(
    request: SearchAccessRequest,
    current: DevicePermissions,
    preferences: SearchPreferences,
    shared: Boolean = false,
): Boolean = when {
    shared || request.purpose == AccessPurpose.SharedStorage -> current.sharedStorage
    request.purpose == AccessPurpose.SelectedFolders -> preferences.folders.any { it in current.readableFolders }
    else -> current.canSearch(request.source, preferences)
}

internal fun completeAccess(
    request: SearchAccessRequest,
    value: SearchPreferences,
    shared: Boolean = false,
): SearchPreferences {
    val withMode = when {
        shared || request.purpose == AccessPurpose.SharedStorage -> value.copy(fileAccessMode = FileAccessMode.SHARED_STORAGE)
        request.purpose == AccessPurpose.SelectedFolders -> value.copy(fileAccessMode = FileAccessMode.FOLDERS)
        else -> value
    }
    return when (request.purpose) {
        AccessPurpose.Search, AccessPurpose.RecoverResult, AccessPurpose.EnableSource -> withMode.copy(enabled = withMode.enabled + request.source)
        AccessPurpose.CalendarWidget -> withMode.copy(enabled = withMode.enabled + SearchSource.CALENDAR, calendarWidgetEnabled = true)
        AccessPurpose.FileContents -> withMode.copy(enabled = withMode.enabled + SearchSource.FILES, fileContents = true)
        else -> withMode
    }
}

internal fun hideAccess(
    request: SearchAccessRequest,
    value: SearchPreferences,
): SearchPreferences = if (request.purpose == AccessPurpose.HomeCalendarWidget) {
    value.copy(calendarWidgetEnabled = false)
} else {
    value.copy(enabled = value.enabled - request.source)
}
