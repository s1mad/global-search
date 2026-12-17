package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.platform.access.SearchAccessRequest

internal sealed interface SettingsSystemAction {
    data class Access(val request: SearchAccessRequest) : SettingsSystemAction

    data object DefaultSearch : SettingsSystemAction

    data object Export : SettingsSystemAction

    data object Import : SettingsSystemAction
}
