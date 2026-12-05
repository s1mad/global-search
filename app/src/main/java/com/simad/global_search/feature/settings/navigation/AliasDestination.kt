package com.simad.global_search.feature.settings.navigation

import com.simad.global_search.data.apps.AppEntry

internal fun AppEntry.aliasDestination() = SettingsDestination.EditAliases(
    componentId = component.flattenToString(),
    label = label,
)
