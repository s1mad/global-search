package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.normalizedAliases

object SettingsChanges {
    fun apply(
        value: SearchPreferences,
        change: SettingsEvent.PreferenceChange,
        availableCalendars: Set<Long> = emptySet(),
    ): SearchPreferences = when (change) {
        is SettingsEvent.LeftHanded -> {
            value.copy(leftHanded = change.enabled)
        }

        is SettingsEvent.DateCalculations -> {
            value.copy(dateCalculations = change.enabled)
        }

        is SettingsEvent.QuickCurrencyEnabled -> {
            value.copy(quickCurrencyEnabled = change.enabled)
        }

        is SettingsEvent.QuickCurrencyPair -> {
            value.copy(quickCurrencyPair = change.pair)
        }

        is SettingsEvent.SuggestedCurrency -> {
            val current = value.suggestedCurrencies
            value.copy(suggestedCurrencies = if (change.enabled) current + change.currency else current - change.currency)
        }

        is SettingsEvent.CurrencySource -> {
            value.copy(rateSource = change.source)
        }

        is SettingsEvent.Fuzzy -> {
            value.copy(fuzzy = change.mode)
        }

        is SettingsEvent.CalendarFlag -> {
            val display = value.calendarDisplay
            val enabled = change.enabled
            value.copy(
                calendarDisplay = when (change.flag) {
                    CalendarDisplayFlag.AllToday -> display.copy(allToday = enabled)
                    CalendarDisplayFlag.Countdown -> display.copy(countdown = enabled)
                    CalendarDisplayFlag.Ongoing -> display.copy(highlightOngoing = enabled)
                    CalendarDisplayFlag.Name -> display.copy(showCalendarName = enabled)
                },
            )
        }

        is SettingsEvent.CalendarColors -> {
            value.copy(calendarDisplay = value.calendarDisplay.copy(colorSource = change.source))
        }

        is SettingsEvent.CalendarPastMinutes -> {
            value.copy(calendarDisplay = value.calendarDisplay.copy(pastMinutes = change.minutes.coerceIn(CalendarDisplay.pastMinuteRange)))
        }

        is SettingsEvent.CalendarCountdownHours -> {
            value.copy(calendarDisplay = value.calendarDisplay.copy(countdownHours = change.hours.coerceIn(CalendarDisplay.countdownHourRange)))
        }

        is SettingsEvent.CalendarSoonMinutes -> {
            value.copy(
                calendarDisplay = value.calendarDisplay.copy(
                    soonMinutes = change.minutes.coerceIn(CalendarDisplay.soonRange),
                ),
            )
        }

        is SettingsEvent.CalendarWidget -> {
            value.copy(calendarWidgetEnabled = change.enabled)
        }

        is SettingsEvent.History -> {
            value.copy(historyEnabled = change.enabled)
        }

        is SettingsEvent.UsageRanking -> {
            value.copy(usageRanking = change.enabled)
        }

        is SettingsEvent.PrioritizeCalculations -> {
            value.copy(prioritizeCalculations = change.enabled)
        }

        is SettingsEvent.SourceOrder -> {
            if (change.sources.size == value.order.size &&
                change.sources.toSet() == value.order.toSet()
            ) {
                value.copy(order = change.sources.toList())
            } else {
                value
            }
        }

        is SettingsEvent.MoveSource -> {
            val order = value.order.toMutableList()
            val from = order.indexOf(change.source)
            if (from < 0) {
                value
            } else {
                val to = (from + change.delta).coerceIn(
                    0,
                    order.lastIndex,
                )
                order.removeAt(from)
                order.add(
                    to,
                    change.source,
                )
                value.copy(order = order)
            }
        }

        is SettingsEvent.SourceEnabled -> {
            value.copy(
                enabled = value.enabled.select(
                    change.source,
                    change.enabled,
                ),
            )
        }

        is SettingsEvent.ExpandedResultLimit -> {
            value.copy(expandedResultLimit = ResultExpansion.normalize(change.limit))
        }

        is SettingsEvent.AppRows -> {
            value.copy(appRows = AppGrid.rows(value = change.count))
        }

        is SettingsEvent.WebRows -> {
            value.copy(webRows = AppGrid.rows(value = change.count))
        }

        is SettingsEvent.AllColumns -> {
            value.copy(resultColumns = value.resultColumns.withAllColumns(change.count))
        }

        is SettingsEvent.Columns -> {
            value.copy(resultColumns = value.resultColumns.withColumns(source = change.source, count = change.count))
        }

        is SettingsEvent.ShowSettingsOnHome -> {
            value.copy(hideSettingsButton = !change.enabled)
        }

        is SettingsEvent.Language -> {
            value.copy(
                languages = value.languages.select(
                    change.language,
                    change.enabled,
                ),
            )
        }

        is SettingsEvent.IconSize -> {
            value.copy(
                iconSize = IconCorners.clampSize(change.size),
            )
        }

        is SettingsEvent.IconCornerRadius -> {
            if (change.radius.isFinite()) {
                value.copy(
                    iconCornerRadius = IconCorners.clampRadius(change.radius),
                )
            } else {
                value
            }
        }

        SettingsEvent.ResetIcons -> {
            value.copy(
                iconSize = IconCorners.DEFAULT_SIZE,
                iconCornerRadius = IconCorners.DEFAULT_RADIUS,
            )
        }

        is SettingsEvent.Palette -> {
            value.copy(palette = change.palette)
        }

        is SettingsEvent.Theme -> {
            value.copy(appearance = change.appearance)
        }

        is SettingsEvent.AnimationsEnabled -> {
            value.copy(animation = value.animation.copy(enabled = change.enabled))
        }

        is SettingsEvent.ManualAnimation -> {
            val animation = value.animation
            if (animation.enabled) {
                value.copy(animation = animation.copy(manualTypes = animation.manualTypes.select(change.type, change.enabled)))
            } else {
                value
            }
        }

        is SettingsEvent.AutomaticAnimation -> {
            val animation = value.animation
            if (animation.enabled && change.type in animation.manualTypes) {
                value.copy(animation = animation.copy(automaticTypes = animation.automaticTypes.select(change.type, change.enabled)))
            } else {
                value
            }
        }

        is SettingsEvent.LowBatteryAnimations -> {
            value.copy(animation = value.animation.copy(lowBattery = change.enabled))
        }

        is SettingsEvent.PowerSaverAnimations -> {
            value.copy(animation = value.animation.copy(powerSaver = change.enabled))
        }

        is SettingsEvent.AnimationsWhilePluggedIn -> {
            value.copy(animation = value.animation.copy(applyWhilePluggedIn = change.enabled))
        }

        is SettingsEvent.AnimationBatteryThreshold -> {
            value.copy(
                animation = value.animation.copy(
                    batteryThreshold = AnimationPreferences.normalizeThreshold(change.percent),
                ),
            )
        }

        is SettingsEvent.AddServicePreset -> {
            val preset = SearchServiceCatalog.preset(change.id)
            if (preset == null || value.searchServices.any { it.id == change.id } || value.previousSearchServices.any { it.id == change.id }) {
                value
            } else {
                value.copy(searchServices = value.searchServices + preset.copy(enabled = true))
            }
        }

        is SettingsEvent.AddAppService -> {
            val component = change.target.fullComponentId
            val previous = value.previousSearchServices.find { it.appComponentId == component }
            when {
                component == null || value.searchServices.any { it.appComponentId == component } -> value

                previous != null -> value.restoreService(previous.id)

                else -> apply(
                    value,
                    SettingsEvent.SaveService(
                        SearchService(
                            id = change.id,
                            title = "",
                            destination = change.target,
                        ),
                    ),
                )
            }
        }

        is SettingsEvent.ServiceOrder -> {
            val services = value.searchServices.associateBy { it.id }
            if (change.ids.size == services.size && change.ids.toSet() == services.keys) {
                value.copy(searchServices = change.ids.map(services::getValue))
            } else {
                value
            }
        }

        is SettingsEvent.MoveService -> {
            val services = value.searchServices
            val index = services.indexOfFirst { it.id == change.id }
            val direction = ServiceMoveDirection.entries.find { it.offset == change.direction }
            if (direction?.isAvailable(index, services.size) == true) {
                value.copy(
                    searchServices = services.toMutableList().apply {
                        add(index + direction.offset, removeAt(index))
                    },
                )
            } else {
                value
            }
        }

        is SettingsEvent.RestoreService -> {
            value.restoreService(change.id)
        }

        is SettingsEvent.ForgetService -> {
            value.copy(
                previousSearchServices = value.previousSearchServices.filterNot { it.id == change.id && !SearchServiceCatalog.isOriginal(it) },
            )
        }

        is SettingsEvent.SaveService -> {
            val service = change.service.normalizedForSearch()
            val original = value.searchServices.find { it.id == service.id }
            val component = service.appComponentId
            val appTaken = component != null && component != original?.appComponentId &&
                (
                    value.searchServices.any { it.appComponentId == component } ||
                        value.previousSearchServices.any { it.appComponentId == component }
                )
            if (!service.valid || appTaken || value.previousSearchServices.any { it.id == service.id } ||
                original?.let(SearchServiceCatalog::isOriginal) == true ||
                (original == null && SearchServiceCatalog.preset(service.id) != null)
            ) {
                value
            } else if (original != null) {
                value.copy(searchServices = value.searchServices.map { if (it.id == service.id) service else it })
            } else {
                value.copy(searchServices = value.searchServices + service)
            }
        }

        is SettingsEvent.RemoveService -> {
            val service = value.searchServices.find { it.id == change.id }
            if (service == null) {
                value
            } else {
                value.copy(
                    searchServices = value.searchServices.filterNot { it.id == change.id },
                    previousSearchServices = value.previousSearchServices.filterNot { it.id == service.id } + service.copy(enabled = false),
                )
            }
        }

        is SettingsEvent.Aliases -> {
            val names = change.names.normalizedAliases()
            value.copy(
                aliases = if (names.isEmpty()) {
                    value.aliases - change.packageName
                } else {
                    value.aliases + (change.packageName to names)
                },
            )
        }

        is SettingsEvent.UpcomingCount -> {
            value.copy(
                upcomingCount = change.count.coerceIn(CalendarDisplay.upcomingCountRange),
            )
        }

        is SettingsEvent.CalendarHorizon -> {
            if (change.days in CalendarDisplay.horizonOptions) value.copy(calendarDays = change.days) else value
        }

        is SettingsEvent.AllCalendars -> {
            value.copy(calendarIds = if (change.enabled) null else availableCalendars)
        }

        is SettingsEvent.CalendarEnabled -> {
            value.copy(
                calendarIds = (value.calendarIds ?: availableCalendars).select(
                    change.id,
                    change.enabled,
                ),
            )
        }

        is SettingsEvent.ContactMessengerEnabled -> {
            val messengers = value.contactMessengers
            value.copy(contactMessengers = if (change.enabled) messengers + change.messenger else messengers - change.messenger)
        }

        is SettingsEvent.ContactActions -> {
            value.copy(contactActions = change.enabled)
        }

        is SettingsEvent.FileContents -> {
            value.copy(fileContents = change.enabled)
        }
    }

    private fun <T> Set<T>.select(
        item: T,
        selected: Boolean,
    ): Set<T> = if (selected) {
        this + item
    } else {
        this -
            item
    }
}

internal val SearchService.appComponentId: String?
    get() = (destination as? SearchServiceDestination.App)?.fullComponentId

internal fun SearchPreferences.canRestoreService(service: SearchService): Boolean {
    val component = service.appComponentId
    return service.valid && searchServices.none { it.id == service.id || (component != null && it.appComponentId == component) }
}

private fun SearchPreferences.restoreService(id: String): SearchPreferences {
    val service = previousSearchServices.find { it.id == id } ?: return this
    if (!canRestoreService(service)) return this
    return copy(
        searchServices = searchServices + service.copy(enabled = true),
        previousSearchServices = previousSearchServices.filterNot { it.id == id },
    )
}
