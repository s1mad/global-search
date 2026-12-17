package com.simad.global_search.data.device

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.files.FileIndexScope

data class DevicePermissions(
    val contacts: Boolean = false,
    val calendar: Boolean = false,
    val sharedStorage: Boolean = false,
    val readableFolders: Set<String> = emptySet(),
    val sms: Boolean = false,
)

internal val SearchSource.requiresSearchAccess: Boolean
    get() = when (this) {
        SearchSource.CALENDAR, SearchSource.CONTACTS, SearchSource.FILES, SearchSource.SMS -> true
        else -> false
    }

internal fun DevicePermissions.canSearch(
    source: SearchSource,
    preferences: SearchPreferences,
): Boolean = when (source) {
    SearchSource.CALENDAR -> calendar
    SearchSource.CONTACTS -> contacts
    SearchSource.SMS -> sms
    SearchSource.FILES -> fileSearchMode(preferences) != null
    else -> true
}

internal fun DevicePermissions.fileSearchMode(preferences: SearchPreferences): FileAccessMode? = FileIndexScope
    .resolve(
        enabled = true,
        preferredMode = preferences.fileAccessMode,
        sharedGranted = sharedStorage,
        roots = preferences.folders.filterTo(linkedSetOf()) { it in readableFolders },
        readContents = preferences.fileContents,
    ).mode

internal fun runtimePermissionNeedsSettings(
    decision: SearchAccessDecision?,
    showRationale: Boolean,
): Boolean = decision == SearchAccessDecision.Denied && !showRationale
