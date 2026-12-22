package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.ColumnPreviewSetting
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.SettingsSourceOrder
import com.simad.global_search.feature.settings.ui.components.rememberCommandsHelp
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import kotlin.math.roundToInt

internal fun sourcesPage(): SettingsPage = listPage(SettingsSection.SOURCES) {
    settingsBlock(key = SettingsSlot.SourcesHelp.name) {
        AnimatedText(
            text = stringResource(R.string.sources_order_help),
            modifier = Modifier.padding(AppDimensions.CardInset),
        )
    }
    val targets = SearchSource.entries.associateWith { source ->
        SettingsCatalog.item("source:${source.name}")
    }
    settingsBlock(key = SettingsSlot.SourceOrder.name, targets = targets.values.toList()) {
        SettingsSourceOrder(
            order = preferences.order,
            targets = targets,
            checked = state::sourceChecked,
            available = state::sourceAvailable,
            onToggle = { source, enabled -> onEvent(SettingsEvent.SourceEnabled(source, enabled)) },
            onReorder = { onEvent(SettingsEvent.SourceOrder(it)) },
            onMove = { source, delta -> onEvent(SettingsEvent.MoveSource(source, delta)) },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.CommandsHelp.name),
            action = { SettingsElementAction.Chevron(onClick = rememberCommandsHelp()) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.PRIORITIZE_CALCULATIONS.id),
            help = R.string.search_calculation_rank_help,
            subtitle = { stringResource(R.string.prioritize_calculations_help) },
            action = { SettingsElementAction.Switch(preferences.prioritizeCalculations) { enabled -> onEvent(SettingsEvent.PrioritizeCalculations(enabled = enabled)) } },
        )
    }
}

internal fun searchPage(): SettingsPage = listPage(SettingsSection.SEARCH) {
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.APP_ROWS.id),
            help = R.string.search_app_rows_help,
            subtitle = { preferences.appRows.toString() },
            action = {
                SettingsElementAction.Slider(
                    value = preferences.appRows.toFloat(),
                    valueRange = AppGrid.MIN_ROWS.toFloat()..AppGrid.MAX_ROWS.toFloat(),
                    steps = AppGrid.MAX_ROWS - AppGrid.MIN_ROWS - 1,
                    onValueChange = { onEvent(SettingsEvent.AppRows(count = it.roundToInt())) },
                    onValueChangeFinished = {},
                )
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.WEB_ROWS.id),
            subtitle = { preferences.webRows.toString() },
            action = {
                SettingsElementAction.Slider(
                    value = preferences.webRows.toFloat(),
                    valueRange = AppGrid.MIN_ROWS.toFloat()..AppGrid.MAX_ROWS.toFloat(),
                    steps = AppGrid.MAX_ROWS - AppGrid.MIN_ROWS - 1,
                    onValueChange = { onEvent(SettingsEvent.WebRows(count = it.roundToInt())) },
                    onValueChangeFinished = {},
                )
            },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.EXPANDED_RESULTS.id),
            help = R.string.search_result_limit_help,
            subtitle = { preferences.expandedResultLimit.toString() },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.SHOW_SETTINGS_ON_HOME.id),
            action = {
                SettingsElementAction.Switch(preferences.showSettingsOnHome) { enabled ->
                    onEvent(SettingsEvent.ShowSettingsOnHome(enabled = enabled))
                }
            },
        )
    }
    dynamicBlock { bindings ->
        if (bindings.preferences.resultColumns.commonCount == null) {
            settingsBlock(key = "mixedColumns", separated = true) {
                AnimatedText(
                    text = stringResource(R.string.column_mixed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = AppDimensions.ScreenInset, vertical = AppDimensions.SettingsControlInset),
                )
            }
        }
    }
    settingsGroup(separated = true, singleChoice = true) {
        for ((setting, count) in listOf(SettingId.ONE_COLUMN to 1, SettingId.TWO_COLUMNS to 2)) {
            this += SettingsRow(
                item = SettingsCatalog.item(setting.id),
                action = {
                    SettingsElementAction.Radio(selected = preferences.resultColumns.commonCount == count) {
                        onEvent(SettingsEvent.AllColumns(count))
                    }
                },
            )
        }
    }
    ResultColumns.settingBySource.forEach { (source, setting) ->
        val item = SettingsCatalog.item(setting.id)
        settingsBlock(key = item.id, separated = true, targets = listOf(item)) {
            ColumnPreviewSetting(
                item = item,
                source = source,
                count = preferences.resultColumns.forSource(source),
                onChange = { onEvent(SettingsEvent.Columns(source, it)) },
            )
        }
    }
    settingsGroup(separated = true) {
        this += SettingsRow(SettingsCatalog.item(SettingId.LANGUAGES.id))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.FUZZY.id),
            help = R.string.search_fuzzy_help,
            subtitle = { stringResource(preferences.fuzzy.title) },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.SEARCH_HISTORY.id),
            subtitle = { stringResource(R.string.search_history_description) },
            action = {
                SettingsElementAction.Switch(preferences.historyEnabled) { enabled ->
                    onEvent(SettingsEvent.History(enabled))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.USAGE_RANKING.id),
            subtitle = { stringResource(R.string.usage_ranking_description) },
            action = {
                SettingsElementAction.Switch(preferences.usageRanking) { enabled ->
                    onEvent(SettingsEvent.UsageRanking(enabled))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.ClearActivity.name),
            action = { SettingsElementAction.Chevron(onClick = onClearActivityClick) },
        )
    }
}

internal fun expandedResultsPage(): SettingsPage = listPage(SettingsSection.EXPANDED_RESULTS) {
    settingsGroup(singleChoice = true) {
        ResultExpansion.options.forEach { limit ->
            this += SettingsRow(
                item = SettingsCatalog.item("expanded:$limit"),
                action = { SettingsElementAction.Radio(selected = preferences.expandedResultLimit == limit, onClick = { onEvent(SettingsEvent.ExpandedResultLimit(limit)) }) },
            )
        }
    }
}

internal fun languagesPage(): SettingsPage = listPage(SettingsSection.LANGUAGES) {
    settingsGroup {
        SearchLanguage.entries.forEach { language ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.Language.option(language)),
                action = {
                    SettingsElementAction.Switch(language in preferences.languages) { enabled ->
                        onEvent(SettingsEvent.Language(language = language, enabled = enabled))
                    }
                },
            )
        }
    }
}

internal fun fuzzyPage(): SettingsPage = listPage(SettingsSection.FUZZY) {
    settingsGroup(singleChoice = true) {
        FuzzyMode.entries.forEach { mode ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.FuzzyMode.option(mode)),
                action = { SettingsElementAction.Radio(selected = preferences.fuzzy == mode, onClick = { onEvent(SettingsEvent.Fuzzy(mode)) }) },
            )
        }
    }
}
