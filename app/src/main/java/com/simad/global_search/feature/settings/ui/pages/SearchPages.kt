package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsMessage
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.SettingsSourceOrder
import com.simad.global_search.feature.settings.ui.components.rememberCommandsHelp
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.components.settingsHeading
import kotlin.math.roundToInt

internal fun sourceOrderPage(): SettingsPage = listPage(SettingsSection.SOURCE_ORDER) {
    settingsBlock(key = "orderHelp") { SettingsMessage(R.string.sources_order_help) }
    settingsBlock(key = SettingsSlot.SourceOrder.name, separated = true) {
        SettingsSourceOrder(
            order = state.preferences.order,
            onReorder = { onEvent(SettingsEvent.SourceOrder(it)) },
            onMove = { source, delta -> onEvent(SettingsEvent.MoveSource(source, delta)) },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.PRIORITIZE_CALCULATIONS.id),
            help = R.string.search_calculation_rank_help,
            action = { SettingsElementAction.Switch(state.preferences.prioritizeCalculations) { enabled -> onEvent(SettingsEvent.PrioritizeCalculations(enabled = enabled)) } },
        )
    }
}

internal fun appsPage(): SettingsPage = listPage(SettingsSection.APPS) {
    settingsGroup { this += sourceSwitchRow(SearchSource.APPS) }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.APP_ROWS.id),
            help = R.string.search_app_rows_help,
            subtitle = { state.preferences.appRows.toString() },
            action = {
                SettingsElementAction.Slider(
                    value = state.preferences.appRows.toFloat(),
                    valueRange = AppGrid.MIN_ROWS.toFloat()..AppGrid.MAX_ROWS.toFloat(),
                    steps = AppGrid.MAX_ROWS - AppGrid.MIN_ROWS - 1,
                    onValueChange = { onEvent(SettingsEvent.AppRows(count = it.roundToInt())) },
                    onValueChangeFinished = {},
                )
            },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.ALIASES.id))
    }
    relatedSettings()
}

internal fun SettingsListScope.webRows() {
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.WEB_ROWS.id),
            subtitle = { state.preferences.webRows.toString() },
            action = {
                SettingsElementAction.Slider(
                    value = state.preferences.webRows.toFloat(),
                    valueRange = AppGrid.MIN_ROWS.toFloat()..AppGrid.MAX_ROWS.toFloat(),
                    steps = AppGrid.MAX_ROWS - AppGrid.MIN_ROWS - 1,
                    onValueChange = { onEvent(SettingsEvent.WebRows(count = it.roundToInt())) },
                    onValueChangeFinished = {},
                )
            },
        )
    }
}

internal fun searchPage(): SettingsPage = listPage(SettingsSection.SEARCH) {
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item(SettingId.LANGUAGES.id))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.FUZZY.id),
            help = R.string.search_fuzzy_help,
            subtitle = { stringResource(state.preferences.fuzzy.title) },
        )
    }
    settingsHeading(R.string.settings_results_heading, separated = true)
    settingsGroup {
        this += SettingsRow(SettingsCatalog.item("sourceOrder"))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.EXPANDED_RESULTS.id),
            help = R.string.search_result_limit_help,
            subtitle = { pluralStringResource(R.plurals.expansion_rows, state.preferences.expandedResultLimit, state.preferences.expandedResultLimit) },
        )
    }
    dynamicBlock { bindings ->
        if (bindings.state.preferences.resultColumns.commonCount == null) {
            settingsBlock(key = "mixedColumns", separated = true) {
                SettingsMessage(R.string.column_mixed)
            }
        }
    }
    settingsGroup(separated = true, singleChoice = true) {
        for ((setting, count) in listOf(SettingId.ONE_COLUMN to 1, SettingId.TWO_COLUMNS to 2)) {
            this += SettingsRow(
                item = SettingsCatalog.item(setting.id),
                action = {
                    SettingsElementAction.Radio(selected = state.preferences.resultColumns.commonCount == count) {
                        onEvent(SettingsEvent.AllColumns(count))
                    }
                },
            )
        }
    }
    settingsHeading(R.string.settings_history_and_ranking, separated = true)
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.SEARCH_HISTORY.id),
            help = R.string.search_history_description,
            action = {
                SettingsElementAction.Switch(state.preferences.historyEnabled) { enabled ->
                    onEvent(SettingsEvent.History(enabled))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.ClearHistory.name),
            action = { SettingsElementAction.Delete { onClearActivityClick(SettingsEvent.ClearActivity.History) } },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.USAGE_RANKING.id),
            help = R.string.usage_ranking_description,
            action = {
                SettingsElementAction.Switch(state.preferences.usageRanking) { enabled ->
                    onEvent(SettingsEvent.UsageRanking(enabled))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.ClearLaunchStatistics.name),
            action = { SettingsElementAction.Delete { onClearActivityClick(SettingsEvent.ClearActivity.LaunchStatistics) } },
        )
    }
}

internal fun expandedResultsPage(): SettingsPage = listPage(SettingsSection.EXPANDED_RESULTS, help = R.string.search_result_limit_help) {
    settingsGroup(singleChoice = true) {
        ResultExpansion.options.forEach { limit ->
            this += SettingsRow(
                item = SettingsCatalog.item("expanded:$limit"),
                action = { SettingsElementAction.Radio(selected = state.preferences.expandedResultLimit == limit, onClick = { onEvent(SettingsEvent.ExpandedResultLimit(limit)) }) },
            )
        }
    }
}

internal fun commandsPage(): SettingsPage = listPage(SettingsSection.COMMANDS) {
    settingsGroup { this += sourceSwitchRow(SearchSource.ACTIONS) }
    sourceColumns(SearchSource.ACTIONS)
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.CommandsHelp.name),
            action = { SettingsElementAction.Chevron(onClick = rememberCommandsHelp()) },
        )
    }
    relatedSettings()
}

internal fun settingsResultsPage(): SettingsPage = listPage(SettingsSection.SETTINGS_RESULTS) {
    settingsGroup {
        this += sourceSwitchRow(SearchSource.SETTINGS)
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.SHOW_SETTINGS_ON_HOME.id),
            action = {
                SettingsElementAction.Switch(state.preferences.showSettingsOnHome) { enabled ->
                    onEvent(SettingsEvent.ShowSettingsOnHome(enabled = enabled))
                }
            },
        )
    }
    sourceColumns(SearchSource.SETTINGS)
    relatedSettings()
}

internal fun languagesPage(): SettingsPage = listPage(SettingsSection.LANGUAGES) {
    settingsGroup {
        SearchLanguage.entries.forEach { language ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.Language.option(language)),
                action = {
                    SettingsElementAction.Switch(language in state.preferences.languages) { enabled ->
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
                action = { SettingsElementAction.Radio(selected = state.preferences.fuzzy == mode, onClick = { onEvent(SettingsEvent.Fuzzy(mode)) }) },
            )
        }
    }
}
