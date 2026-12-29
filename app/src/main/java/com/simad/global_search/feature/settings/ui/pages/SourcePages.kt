package com.simad.global_search.feature.settings.ui.pages

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.settingsText
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.ColumnPreviewSetting
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.requestAccess
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.components.settingsHeading
import com.simad.global_search.platform.access.AccessPurpose

internal fun sourcesPage(): SettingsPage = listPage(SettingsSection.SOURCES) {
    val headings = listOf(R.string.settings_sources_device, R.string.settings_sources_tools)
    SettingsCatalog.sourceGroups.forEachIndexed { index, sections ->
        settingsHeading(headings[index], separated = index > 0)
        settingsGroup {
            sections.forEach { section ->
                val item = SettingsCatalog.itemsOn(SettingsSection.SOURCES).single { it.destination == section }
                this += SettingsRow(
                    item = item,
                    subtitle = {
                        val sources = SettingsCatalog.sourcesOn(section)
                        if (sources.size == 1 || state.sourceChecked(SearchSource.CALCULATOR) == state.sourceChecked(SearchSource.CONVERTER)) {
                            sourceStatus(sources.first())
                        } else {
                            stringResource(
                                R.string.settings_source_status_pair,
                                sourceStatus(SearchSource.CALCULATOR),
                                sourceStatus(SearchSource.CONVERTER),
                            )
                        }
                    },
                )
            }
        }
    }
    relatedSettings()
}

@Composable
private fun SettingsBindings.sourceStatus(source: SearchSource): String = when {
    !state.sourceChecked(source) -> stringResource(R.string.settings_source_off)
    state.sourceAvailable(source) -> stringResource(R.string.settings_source_on)
    else -> stringResource(R.string.settings_source_on_no_access)
}

internal fun sourceSwitchRow(
    source: SearchSource,
    @StringRes label: Int = R.string.settings_show_source,
): SettingsRow = SettingsRow(
    item = SettingsCatalog.item("source:${source.name}"),
    title = settingsText(label),
    action = {
        SettingsElementAction.Switch(checked = state.sourceChecked(source)) { enabled ->
            onEvent(SettingsEvent.SourceEnabled(source, enabled))
        }
    },
)

internal fun sourceAccessRow(
    source: SearchSource,
    id: String,
): SettingsRow = SettingsRow(
    item = SettingsCatalog.item(id),
    subtitle = { stringResource(if (state.sourceAvailable(source)) R.string.access_granted else R.string.settings_source_no_access) },
    action = {
        SettingsElementAction.Chevron { requestAccess(source, AccessPurpose.ManagePermission) }
    },
)

internal fun SettingsListScope.sourceColumns(source: SearchSource) {
    val item = SettingsCatalog.item(ResultColumns.settingBySource.getValue(source).id)
    settingsBlock(key = item.id, separated = true, targets = listOf(item)) {
        ColumnPreviewSetting(
            item = item,
            source = source,
            count = state.preferences.resultColumns.forSource(source),
            onChange = { onEvent(SettingsEvent.Columns(source, it)) },
        )
    }
}

internal fun SettingsListScope.relatedSettings(contacts: Boolean = false) {
    settingsHeading(R.string.settings_related, separated = true)
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item("sourceOrder"), searchable = false)
        if (contacts) {
            this += SettingsRow(
                item = SettingsCatalog.item(SettingId.CONTACTS.id),
                searchable = false,
                subtitle = { stringResource(R.string.settings_sms_contact_names) },
            )
        }
    }
}
