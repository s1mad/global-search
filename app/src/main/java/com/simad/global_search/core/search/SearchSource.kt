package com.simad.global_search.core.search

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class SearchSource(
    @StringRes val title: Int,
    internal val queryPrefixes: Set<String> = emptySet(),
) {
    APPS(
        title = R.string.apps,
        queryPrefixes = setOf("apps", "приложения"),
    ),
    CALENDAR(
        title = R.string.settings_calendar,
        queryPrefixes = setOf("calendar", "календарь"),
    ),
    SETTINGS(
        title = R.string.settings_title,
        queryPrefixes = setOf("settings", "настройки"),
    ),
    ACTIONS(R.string.commands),
    CALCULATOR(
        title = R.string.calculator,
        queryPrefixes = setOf("calc", "calculator", "калькулятор"),
    ),
    CONVERTER(
        title = R.string.unit_converter,
        queryPrefixes = setOf("convert", "конвертер"),
    ),
    CONTACTS(
        title = R.string.contacts,
        queryPrefixes = setOf("contacts", "контакты"),
    ),
    SMS(
        title = R.string.sms_source,
        queryPrefixes = setOf("sms", "смс"),
    ),
    FILES(
        title = R.string.files,
        queryPrefixes = setOf("files", "файлы"),
    ),
    WEB(R.string.web),
}
