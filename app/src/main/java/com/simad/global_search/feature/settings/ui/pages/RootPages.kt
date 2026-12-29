package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.navigation.aliasDestination
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.ui.components.SettingsMessage
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup

internal fun mainPage(): SettingsPage = listPage(SettingsSection.MAIN) {
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item(SettingId.SOURCES.id), subtitle = { stringResource(R.string.settings_sources_summary) })
        this += SettingsRow(SettingsCatalog.item(SettingId.SEARCH.id), subtitle = { stringResource(R.string.settings_search_summary) })
        this += SettingsRow(SettingsCatalog.item(SettingId.APPEARANCE.id), subtitle = { stringResource(R.string.settings_appearance_summary) })
        this += SettingsRow(SettingsCatalog.item("transfer"), subtitle = { stringResource(R.string.settings_transfer_summary) })
    }
}

internal fun transferPage(): SettingsPage = listPage(SettingsSection.TRANSFER) {
    settingsBlock(key = "transferDescription") { SettingsMessage(R.string.settings_transfer_description) }
    actions(
        separated = true,
        key = SettingsSlot.SettingsFileActions.name,
        onSecondary = { onSystemAction(SettingsSystemAction.Export) },
        onPrimary = { onSystemAction(SettingsSystemAction.Import) },
    )
}

internal fun aliasesPage(): SettingsPage = SettingsPage.AppPicker(SettingsCatalog.title(SettingsSection.ALIASES), AppEntry::aliasDestination)
