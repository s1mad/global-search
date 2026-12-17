package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.navigation.aliasDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsHelpButton
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.localization.rateSourceShortLabel

internal fun mainPage(): SettingsPage = listPage(SettingsSection.MAIN) {
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item(SettingId.SEARCH.id))
        this += SettingsRow(SettingsCatalog.item(SettingId.SOURCES.id))
        this += SettingsRow(SettingsCatalog.item(SettingId.ALIASES.id))
    }
    settingsGroup(separated = true) {
        this += SettingsRow(SettingsCatalog.item(SettingId.APPEARANCE.id))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.HAND.id),
            action = {
                SettingsElementAction.Switch(preferences.leftHanded) { enabled ->
                    onEvent(SettingsEvent.LeftHanded(enabled))
                }
            },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(SettingsCatalog.item(SettingId.SERVICES.id))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.MATH.id),
            subtitle = { stringResource(preferences.rateSource.rateSourceShortLabel) },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.CALENDAR.id))
        this += SettingsRow(SettingsCatalog.item(SettingId.CONTACTS.id))
        this += SettingsRow(SettingsCatalog.item(SettingId.FILES.id))
    }
    actions(
        key = SettingsSlot.SettingsFileActions.name,
        onSecondary = { onSystemAction(SettingsSystemAction.Export) },
        onPrimary = { onSystemAction(SettingsSystemAction.Import) },
        separated = true,
    )
    settingsBlock(key = "defaultSearchHelp", separated = true) {
        val title = stringResource(R.string.default_search_title)
        SettingsElement(
            title = title,
            action = null,
            accessory = { SettingsHelpButton(title = title, text = stringResource(R.string.default_search_help)) },
        )
    }
}

internal fun aliasesPage(): SettingsPage = SettingsPage.AppPicker(SettingsCatalog.title(SettingsSection.ALIASES), AppEntry::aliasDestination)
