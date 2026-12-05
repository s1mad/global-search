package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.catalog.SettingsText
import com.simad.global_search.feature.settings.presentation.CalendarDisplayFlag
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.CalendarPastPeriod
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.bind
import com.simad.global_search.feature.settings.ui.components.calendarPastPeriodLabel
import com.simad.global_search.feature.settings.ui.components.requestAccess
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.platform.access.AccessPurpose

internal fun calendarPage(): SettingsPage = listPage(SettingsSection.CALENDAR) {
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.CalendarAccess.name),
            subtitle = {
                stringResource(if (device.permissions.calendar) R.string.access_granted else R.string.tap_to_allow_upcoming_events)
            },
            action = {
                SettingsElementAction.Chevron {
                    requestAccess(SearchSource.CALENDAR, AccessPurpose.ManagePermission)
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_WIDGET.id),
            action = {
                SettingsElementAction.Switch(state.calendarWidgetChecked) { enabled ->
                    onEvent(SettingsEvent.CalendarWidget(enabled))
                }
            },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.UpcomingEvents.name),
            subtitle = { preferences.upcomingCount.toString() },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.CalendarLookAhead.name),
            subtitle = { pluralStringResource(R.plurals.calendar_days, preferences.calendarDays, preferences.calendarDays) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_TODAY.id),
            action = {
                SettingsElementAction.Switch(preferences.calendarDisplay.allToday) {
                    onEvent(SettingsEvent.CalendarFlag(flag = CalendarDisplayFlag.AllToday, enabled = it))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_PAST.id),
            subtitle = { calendarPastPeriodLabel(hours = preferences.calendarDisplay.pastHours) },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_COUNTDOWN.id),
            action = {
                SettingsElementAction.Switch(preferences.calendarDisplay.countdown) {
                    onEvent(SettingsEvent.CalendarFlag(flag = CalendarDisplayFlag.Countdown, enabled = it))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_COUNTDOWN_WINDOW.id),
            subtitle = { pluralStringResource(R.plurals.calendar_hours, preferences.calendarDisplay.countdownHours, preferences.calendarDisplay.countdownHours) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_SOON.id),
            subtitle = { calendarSoonLabel(minutes = preferences.calendarDisplay.soonMinutes) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_ONGOING.id),
            action = {
                SettingsElementAction.Switch(preferences.calendarDisplay.highlightOngoing) {
                    onEvent(SettingsEvent.CalendarFlag(flag = CalendarDisplayFlag.Ongoing, enabled = it))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_PROGRESS.id),
            action = {
                SettingsElementAction.Switch(preferences.calendarDisplay.showProgress) {
                    onEvent(SettingsEvent.CalendarFlag(flag = CalendarDisplayFlag.Progress, enabled = it))
                }
            },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_COLORS.id),
            subtitle = { stringResource(preferences.calendarDisplay.colorSource.title) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CALENDAR_NAME.id),
            action = {
                SettingsElementAction.Switch(preferences.calendarDisplay.showCalendarName) {
                    onEvent(SettingsEvent.CalendarFlag(flag = CalendarDisplayFlag.Name, enabled = it))
                }
            },
        )
    }
}

internal fun calendarPastPage(): SettingsPage = listPage(SettingsSection.CALENDAR_PAST) {
    val period = SettingsCatalog.item("calendarPastSlider")
    val hours = SettingsCatalog.item("calendarPastHours")
    val apply = SettingsCatalog.item("calendarPastApply")
    settingsBlock(key = period.id, targets = listOf(period, hours, apply)) {
        CalendarPastPeriod(
            preferences.calendarDisplay.pastHours,
            { onEvent(SettingsEvent.CalendarPastHours(hours = it)) },
            period,
            hours,
            apply,
        )
    }
}

internal fun calendarPreviewPage(): SettingsPage = listPage(SettingsSection.CALENDAR_PREVIEW) {
    settingsGroup(singleChoice = true) {
        CalendarDisplay.upcomingCountRange.forEach { count ->
            this += SettingsRow(
                item = SettingsCatalog.item("calendarPreviewCount:$count"),
                action = { SettingsElementAction.Radio(selected = preferences.upcomingCount == count, onClick = { onEvent(SettingsEvent.UpcomingCount(count)) }) },
            )
        }
    }
}

internal fun calendarHorizonPage(): SettingsPage = listPage(SettingsSection.CALENDAR_HORIZON) {
    numericChoices(
        key = "calendarHorizonDays",
        presets = CalendarDisplay.horizonOptions,
        title = { SettingsCatalog.quantityText(R.plurals.calendar_days, it) },
        current = { preferences.calendarDays },
        onSelect = { onEvent(SettingsEvent.CalendarHorizon(it)) },
    )
}

internal fun calendarColorsPage(): SettingsPage = listPage(SettingsSection.CALENDAR_COLORS) {
    settingsGroup(singleChoice = true) {
        CalendarColorSource.entries.forEach { source ->
            this += SettingsRow(
                item = SettingsCatalog.item("calendarColor:${source.name}"),
                action = { SettingsElementAction.Radio(selected = preferences.calendarDisplay.colorSource == source, onClick = { onEvent(SettingsEvent.CalendarColors(source)) }) },
            )
        }
    }
}

internal fun calendarCountdownPage(): SettingsPage = listPage(SettingsSection.CALENDAR_COUNTDOWN) {
    numericChoices(
        key = "calendarCountdownHours",
        presets = CalendarDisplay.countdownHourOptions,
        title = { SettingsCatalog.quantityText(R.plurals.calendar_hours, it) },
        current = { preferences.calendarDisplay.countdownHours },
        onSelect = { onEvent(SettingsEvent.CalendarCountdownHours(it)) },
    )
}

internal fun calendarSoonPage(): SettingsPage = listPage(SettingsSection.CALENDAR_SOON) {
    numericChoices(
        key = "calendarSoonMinutes",
        presets = CalendarDisplay.soonOptions,
        title = SettingsCatalog::calendarSoonText,
        current = { preferences.calendarDisplay.soonMinutes },
        onSelect = { onEvent(SettingsEvent.CalendarSoonMinutes(it)) },
    )
}

private fun SettingsListScope.numericChoices(
    key: String,
    presets: List<Int>,
    title: (Int) -> SettingsText,
    current: SettingsBindings.() -> Int,
    onSelect: SettingsBindings.(Int) -> Unit,
) {
    fun item(value: Int) = SettingsItem("$key:$value", title(value))
    val fixed = presets.associateWith { SettingsCatalog.item("$key:$it") }
    block { bindings ->
        val selected = bindings.current()
        (presets + selected)
            .distinct()
            .sorted()
            .map { value ->
                SettingsRow(
                    item = fixed[value] ?: item(value),
                    searchable = value in fixed,
                    action = {
                        SettingsElementAction.Radio(selected = selected == value, onClick = { onSelect(value) })
                    },
                )
            }.bind(bindings, separated = false, singleChoice = true, groupKey = "radio:$key:${presets.first()}")
    }
}

@Composable
private fun calendarSoonLabel(minutes: Int): String = SettingsCatalog.calendarSoonText(minutes).resolve(LocalContext.current)
