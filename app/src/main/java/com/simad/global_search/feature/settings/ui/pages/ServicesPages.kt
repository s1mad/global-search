package com.simad.global_search.feature.settings.ui.pages

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.navigation.NewServiceKind
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.SettingsServiceHeading
import com.simad.global_search.feature.settings.ui.components.SettingsServicePreset
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.theme.AppDimensions

internal fun servicesPage(): SettingsPage = listPage(SettingsSection.SERVICES) {
    actions(
        key = "service_actions",
        onSecondary = { onNavigate(SettingsDestination.NewService(kind = NewServiceKind.WEBSITE)) },
        onPrimary = { onNavigate(SettingsDestination.NewService(kind = NewServiceKind.APPLICATION)) },
        modifier = Modifier.padding(bottom = AppDimensions.SettingsRowGap),
    )
    val builtIns = SearchServiceCatalog.services.associate { it.id to SettingsCatalog.item("preset:${it.id}") }
    dynamicBlock { bindings ->
        val services = bindings.preferences.searchServices
        val (enabled, disabled) = services.partition { it.enabled }
        serviceRows(title = R.string.search_services_enabled, services = enabled, builtIns = builtIns)
        serviceRows(title = R.string.search_services_disabled, services = disabled, builtIns = builtIns)
        val configured = services.mapTo(mutableSetOf()) { it.id }
        val presets = SearchServiceCatalog.services.filterNot { it.id in configured }
        if (presets.isNotEmpty()) {
            serviceHeading(title = R.string.available_search_services)
            presets.forEach { service ->
                val target = builtIns.getValue(service.id)
                settingsBlock(key = target.id, targets = listOf(target)) {
                    SettingsServicePreset(service, target) {
                        onEvent(SettingsEvent.SaveService(service = service.copy(enabled = true)))
                    }
                }
            }
        }
    }
}

private fun SettingsListScope.serviceRows(
    @StringRes title: Int,
    services: List<SearchService>,
    builtIns: Map<String, SettingsItem>,
) {
    if (services.isEmpty()) return
    serviceHeading(title)
    settingsGroup {
        services.forEach { service ->
            val preset = builtIns[service.id]
            val display = SettingsCatalog.serviceItem(service)
            this += SettingsRow(
                item = preset ?: display,
                key = service.id,
                title = display.title,
                searchable = preset != null,
                leading = {
                    SearchServiceBadge(service = service, title = display.title.resolve(LocalContext.current))
                },
                action = {
                    SettingsElementAction.SwitchWithChevron(
                        checked = service.enabled,
                        onCheckedChange = { onEvent(SettingsEvent.ServiceEnabled(id = service.id, enabled = it)) },
                        onClick = { onNavigate(SettingsDestination.EditService(id = service.id)) },
                        navigationLabel = stringResource(R.string.edit_search_service, display.title.resolve(LocalContext.current)),
                    )
                },
            )
        }
    }
}

private fun SettingsListScope.serviceHeading(
    @StringRes title: Int,
) {
    settingsBlock(key = "services_heading_$title") {
        SettingsServiceHeading(title)
    }
}
