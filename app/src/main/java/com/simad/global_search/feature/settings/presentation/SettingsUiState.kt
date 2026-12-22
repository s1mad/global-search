package com.simad.global_search.feature.settings.presentation

import android.graphics.Bitmap
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.canSearch
import com.simad.global_search.data.device.fileSearchMode
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.presentation.ServicePresentation
import com.simad.global_search.presentation.presentService

data class SettingsEditorState(
    val iconSize: Float? = null,
    val iconCornerRadius: Float? = null,
    val animationBatteryThreshold: Int? = null,
    val pendingImport: SettingsImport? = null,
    internal val importAccess: ImportedAccess? = null,
    val importComplete: Boolean = false,
)

data class SettingsUiState(
    val preferences: SearchPreferences = SearchPreferences(),
    val device: DeviceData = DeviceData(),
    val editor: SettingsEditorState = SettingsEditorState(),
    val websiteIcons: Map<SearchServiceDestination, Bitmap> = emptyMap(),
) {
    internal fun present(service: SearchService): ServicePresentation = presentService(service, websiteIcons, device.apps)

    internal fun excludedServiceApps(editedId: String?): Set<String> {
        val active = preferences.searchServices.filterNot { it.id == editedId }
        val taken = if (editedId == null) active else active + preferences.previousSearchServices
        return taken.mapNotNullTo(mutableSetOf()) { it.appComponentId }
    }

    internal val serviceCatalog: List<ServicePreset>
        get() {
            val active = preferences.searchServices.mapTo(mutableSetOf()) { it.id }
            val previous = preferences.previousSearchServices.mapTo(mutableSetOf()) { it.id }
            return SearchServiceCatalog.services.map { service ->
                val status = when (service.id) {
                    in active -> ServicePresetStatus.ACTIVE
                    in previous -> ServicePresetStatus.PREVIOUS
                    else -> ServicePresetStatus.AVAILABLE
                }
                ServicePreset(service, status, present(service))
            }
        }

    internal val activeServices: List<ActiveService>
        get() = preferences.searchServices.mapIndexed { index, service ->
            ActiveService(
                service = service,
                editable = !SearchServiceCatalog.isOriginal(service),
                moves = ServiceMoveDirection.entries.filter { it.isAvailable(index, preferences.searchServices.size) },
                presentation = present(service),
            )
        }

    internal val previousServices: List<PreviousService>
        get() = preferences.previousSearchServices.map {
            PreviousService(
                service = it,
                canRestore = preferences.canRestoreService(it),
                canForget = !SearchServiceCatalog.isOriginal(it),
                presentation = present(it),
            )
        }

    val iconSize: Float
        get() = editor.iconSize ?: preferences.iconSize.toFloat()

    val iconCornerRadius: Float
        get() = editor.iconCornerRadius ?: preferences.iconCornerRadius

    val animationBatteryThreshold: Int
        get() = editor.animationBatteryThreshold ?: preferences.animation.batteryThreshold

    internal fun sourceAvailable(source: SearchSource): Boolean = device.permissions.canSearch(source, preferences)

    internal fun sourceChecked(source: SearchSource): Boolean = source in preferences.enabled

    internal val calendarWidgetChecked: Boolean
        get() = preferences.calendarWidgetEnabled

    internal val fileContentsChecked: Boolean
        get() = preferences.fileContents

    internal val usesSharedStorage: Boolean
        get() = device.permissions.fileSearchMode(preferences) == FileAccessMode.SHARED_STORAGE

    internal fun accessRequestFor(event: SettingsEvent): SearchAccessRequest? = when (event) {
        is SettingsEvent.SourceEnabled -> if (event.enabled && !sourceAvailable(event.source)) {
            SearchAccessRequest(event.source, AccessPurpose.EnableSource)
        } else {
            null
        }

        is SettingsEvent.CalendarWidget -> if (event.enabled && (!sourceChecked(SearchSource.CALENDAR) || !sourceAvailable(SearchSource.CALENDAR))) {
            SearchAccessRequest(SearchSource.CALENDAR, AccessPurpose.CalendarWidget)
        } else {
            null
        }

        is SettingsEvent.FileContents -> if (event.enabled && (!sourceChecked(SearchSource.FILES) || !sourceAvailable(SearchSource.FILES))) {
            SearchAccessRequest(SearchSource.FILES, AccessPurpose.FileContents)
        } else {
            null
        }

        else -> null
    }
}

internal enum class ServicePresetStatus { AVAILABLE, ACTIVE, PREVIOUS }

internal data class ServicePreset(
    val service: SearchService,
    val status: ServicePresetStatus,
    val presentation: ServicePresentation,
)

internal data class PreviousService(
    val service: SearchService,
    val canRestore: Boolean,
    val canForget: Boolean,
    val presentation: ServicePresentation,
)

internal data class ActiveService(
    val service: SearchService,
    val editable: Boolean,
    val moves: List<ServiceMoveDirection>,
    val presentation: ServicePresentation,
)

internal enum class ServiceMoveDirection(val offset: Int) {
    EARLIER(-1),
    LATER(1),
    ;

    fun isAvailable(
        index: Int,
        count: Int,
    ): Boolean = index in 0 until count && index + offset in 0 until count
}
