package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.platform.access.SearchAccessRequest

internal sealed interface SettingsSystemAction {
    data class Access(val request: SearchAccessRequest) : SettingsSystemAction

    data class GrantImportedSource(val item: ImportedAccessItem.Source) : SettingsSystemAction

    data object Export : SettingsSystemAction

    data class SelectImportFolder(val uri: String) : SettingsSystemAction

    data object Import : SettingsSystemAction
}
