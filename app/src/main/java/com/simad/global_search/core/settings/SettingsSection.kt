package com.simad.global_search.core.settings

import kotlinx.serialization.Serializable

@Serializable
internal enum class SettingsSection {
    MAIN,
    SOURCES,
    SOURCE_ORDER,
    APPS,
    SMS,
    COMMANDS,
    SETTINGS_RESULTS,
    TRANSFER,
    SERVICES,
    SERVICE_CATALOG,
    PREVIOUS_SERVICES,
    MATH,
    SUGGESTED_CURRENCIES,
    CALENDAR,
    ALIASES,
    APPEARANCE,
    SEARCH,
    EXPANDED_RESULTS,
    CALENDAR_PAST,
    CALENDAR_PREVIEW,
    CALENDAR_HORIZON,
    CALENDAR_COLORS,
    ACCESS,
    FILES,
    FILE_FOLDERS,
    MESSENGERS,
    LANGUAGES,
    FUZZY,
    CALENDAR_COUNTDOWN,
    CALENDAR_SOON,
}
