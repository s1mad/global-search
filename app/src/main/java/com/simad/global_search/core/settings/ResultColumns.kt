package com.simad.global_search.core.settings

import com.simad.global_search.core.search.SearchSource
import kotlinx.serialization.Serializable

@Serializable
data class ResultColumns(
    val contacts: Int = 2,
    val files: Int = 2,
    val settings: Int = 2,
    val actions: Int = 2,
    val sms: Int = 2,
) {
    fun forSource(source: SearchSource): Int = when (source) {
        SearchSource.CONTACTS -> contacts
        SearchSource.FILES -> files
        SearchSource.SMS -> sms
        SearchSource.SETTINGS -> settings
        SearchSource.ACTIONS -> actions
        SearchSource.APPS, SearchSource.WEB -> AppGrid.COLUMNS
        else -> 1
    }

    fun withColumns(
        source: SearchSource,
        count: Int,
    ): ResultColumns {
        val value = count.coerceIn(range)
        return when (source) {
            SearchSource.CONTACTS -> copy(contacts = value)
            SearchSource.FILES -> copy(files = value)
            SearchSource.SMS -> copy(sms = value)
            SearchSource.SETTINGS -> copy(settings = value)
            SearchSource.ACTIONS -> copy(actions = value)
            else -> this
        }
    }

    internal val commonCount: Int?
        get() = editableSources.map(::forSource).distinct().singleOrNull()

    internal fun withAllColumns(count: Int): ResultColumns = editableSources.fold(this) { columns, source ->
        columns.withColumns(source, count)
    }

    internal fun normalized(): ResultColumns = editableSources.fold(this) { columns, source ->
        columns.withColumns(source = source, count = columns.forSource(source))
    }

    companion object {
        val range = 1..2
        internal val settingBySource = mapOf(
            SearchSource.CONTACTS to SettingId.CONTACT_COLUMNS,
            SearchSource.FILES to SettingId.FILE_COLUMNS,
            SearchSource.SMS to SettingId.SMS_COLUMNS,
            SearchSource.SETTINGS to SettingId.SETTING_COLUMNS,
            SearchSource.ACTIONS to SettingId.COMMAND_COLUMNS,
        )
        val editableSources = settingBySource.keys.toList()
    }
}
