package com.simad.global_search.data.preferences

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import kotlinx.coroutines.flow.StateFlow

interface PreferencesRepository {
    val state: StateFlow<SearchPreferences>
    val activity: StateFlow<SearchActivityHistory>

    fun clearHistory()

    fun clearLaunchStatistics()

    fun update(transform: (SearchPreferences) -> SearchPreferences)

    fun record(
        id: String,
        title: String,
        source: SearchSource,
        query: String,
    )
}
