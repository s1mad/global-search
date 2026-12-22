package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.R
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.ServiceMoveDirection
import com.simad.global_search.feature.settings.presentation.ServicePresetStatus
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.ReorderRows
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.SettingsServiceHeading
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppDimensions

internal fun servicesPage(): SettingsPage = listPage(SettingsSection.SERVICES, help = R.string.search_services_help) {
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item("add_service"))
        this += SettingsRow(SettingsCatalog.item("previous_services"))
    }
    settingsBlock(key = "active_services_gap") { Spacer(Modifier.height(AppDimensions.SearchServiceGroupGap - AppDimensions.SettingsRowGap * 2)) }
    dynamicBlock { bindings ->
        val services = bindings.state.activeServices.associateBy { it.service.id }
        if (services.isEmpty()) {
            settingsBlock(key = "active_services_empty") { SettingsServiceHeading(R.string.no_search_services) }
        } else {
            settingsBlock(key = "active_services", reorderable = true) {
                val moveLater = stringResource(R.string.move_service_later)
                val moveEarlier = stringResource(R.string.move_service_earlier)
                ReorderRows(
                    ids = services.keys.toList(),
                    reorder = { onEvent(SettingsEvent.ServiceOrder(it)) },
                    handleSize = scaledIconSize(AppDimensions.SearchServiceBadgeSize, AppDimensions.BadgeSize),
                    label = { id ->
                        val row = services.getValue(id)
                        SettingsCatalog.serviceItem(row.service, row.presentation::titleFor).title.resolve(LocalContext.current)
                    },
                ) { id, shape, handle ->
                    val (service, editable, moves, presentation) = services.getValue(id)
                    val label = SettingsCatalog.serviceItem(service, presentation::titleFor).title.resolve(LocalContext.current)
                    SettingsElement(
                        title = label,
                        modifier = if (moves.isEmpty()) {
                            Modifier
                        } else {
                            Modifier.semantics {
                                customActions = moves.map { direction ->
                                    val moveLabel = when (direction) {
                                        ServiceMoveDirection.EARLIER -> moveEarlier
                                        ServiceMoveDirection.LATER -> moveLater
                                    }
                                    CustomAccessibilityAction(moveLabel) {
                                        onEvent(SettingsEvent.MoveService(id, direction.offset))
                                        true
                                    }
                                }
                            }
                        },
                        leading = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (moves.isNotEmpty()) handle()
                                SearchServiceBadge(icon = presentation.icon, modifier = Modifier.testTag("service_badge"))
                            }
                        },
                        shape = shape,
                        action = SettingsElementAction.Chevron(
                            navigationLabel = if (editable) stringResource(R.string.edit_search_service, label) else null,
                        ) {
                            onNavigate(if (editable) SettingsDestination.EditService(id) else SettingsDestination.ServiceDetails(id))
                        },
                    )
                }
            }
        }
    }
}

internal fun serviceCatalogPage(): SettingsPage = listPage(SettingsSection.SERVICE_CATALOG) {
    settingsBlock(key = "custom_service_heading") { SettingsServiceHeading(R.string.create_search_service) }
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item("service_app"),
            subtitle = { stringResource(R.string.copy_and_open_app) },
            action = { SettingsElementAction.Chevron { onNavigate(SettingsDestination.PickServiceApp()) } },
        )
        this += SettingsRow(
            item = SettingsCatalog.item("service_website"),
            subtitle = { stringResource(R.string.add_search_website_description) },
            action = { SettingsElementAction.Chevron { onNavigate(SettingsDestination.NewWebsiteService) } },
        )
    }
    settingsBlock(key = "service_catalog_heading", separated = true) { SettingsServiceHeading(R.string.available_search_services) }
    dynamicBlock { bindings ->
        settingsGroup {
            bindings.state.serviceCatalog.forEach { (service, status, presentation) ->
                this += SettingsRow(
                    item = SettingsCatalog.item("preset:${service.id}"),
                    subtitle = {
                        when (status) {
                            ServicePresetStatus.AVAILABLE -> null
                            ServicePresetStatus.ACTIVE -> stringResource(R.string.service_already_added)
                            ServicePresetStatus.PREVIOUS -> stringResource(R.string.previous_search_services)
                        }
                    },
                    leading = { SearchServiceBadge(icon = presentation.icon) },
                    action = { SettingsElementAction.Chevron { onNavigate(SettingsDestination.ServiceDetails(service.id)) } },
                )
            }
        }
    }
}

internal fun previousServicesPage(): SettingsPage = listPage(SettingsSection.PREVIOUS_SERVICES) {
    dynamicBlock { bindings ->
        val previous = bindings.state.previousServices
        if (previous.isEmpty()) {
            settingsBlock(key = "previous_services_empty") { SettingsServiceHeading(R.string.no_previous_search_services) }
        }
        settingsGroup {
            previous.forEach { (service, _, _, presentation) ->
                this += SettingsRow(
                    item = SettingsCatalog.serviceItem(service, presentation::titleFor),
                    key = service.id,
                    searchable = false,
                    leading = { SearchServiceBadge(icon = presentation.icon) },
                    action = { SettingsElementAction.Chevron { onNavigate(SettingsDestination.ServiceDetails(service.id)) } },
                )
            }
        }
    }
}
