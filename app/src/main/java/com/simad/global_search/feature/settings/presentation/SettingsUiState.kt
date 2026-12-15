package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.canSearch
import com.simad.global_search.data.device.fileSearchMode
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest

data class SettingsEditorState(
    val iconSize: Float? = null,
    val iconCornerRadius: Float? = null,
    val animationBatteryThreshold: Int? = null,
    val pendingImport: SearchPreferences? = null,
    val importNeedsFolderAccess: Boolean? = null,
)

data class SettingsUiState(
    val preferences: SearchPreferences = SearchPreferences(),
    val device: DeviceData = DeviceData(),
    val editor: SettingsEditorState = SettingsEditorState(),
) {
    val iconSize: Float
        get() = editor.iconSize ?: preferences.iconSize.toFloat()

    val iconCornerRadius: Float
        get() = editor.iconCornerRadius ?: preferences.iconCornerRadius

    val animationBatteryThreshold: Int
        get() = editor.animationBatteryThreshold ?: preferences.animation.batteryThreshold

    internal fun sourceAvailable(source: SearchSource): Boolean = device.permissions.canSearch(source, preferences)

    internal fun sourceChecked(source: SearchSource): Boolean = source in preferences.enabled && sourceAvailable(source)

    internal val calendarWidgetChecked: Boolean
        get() = preferences.calendarWidgetEnabled && sourceChecked(SearchSource.CALENDAR)

    internal val fileContentsChecked: Boolean
        get() = preferences.fileContents && sourceChecked(SearchSource.FILES)

    internal val usesSharedStorage: Boolean
        get() = device.permissions.fileSearchMode(preferences) == FileAccessMode.SHARED_STORAGE

    internal fun accessRequestFor(event: SettingsEvent): SearchAccessRequest? = when (event) {
        is SettingsEvent.SourceEnabled -> if (event.enabled && !sourceAvailable(event.source)) {
            SearchAccessRequest(event.source, AccessPurpose.EnableSource)
        } else {
            null
        }

        is SettingsEvent.CalendarWidget -> if (event.enabled && !sourceChecked(SearchSource.CALENDAR)) {
            SearchAccessRequest(SearchSource.CALENDAR, AccessPurpose.CalendarWidget)
        } else {
            null
        }

        is SettingsEvent.FileContents -> if (event.enabled && !sourceChecked(SearchSource.FILES)) {
            SearchAccessRequest(SearchSource.FILES, AccessPurpose.FileContents)
        } else {
            null
        }

        else -> null
    }
}
