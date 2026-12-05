package com.simad.global_search.data.device

import android.content.Context
import androidx.core.content.edit
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class SearchAccessHistory
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val storage = context.getSharedPreferences("search_access", Context.MODE_PRIVATE)
        private val decisions = MutableStateFlow(
            SearchSource.entries
                .mapNotNull { source ->
                    SearchAccessDecision.fromStoredValue(storage.getString(source.name, null))?.let { source to it }
                }.toMap(),
        )
        val state = decisions.asStateFlow()

        @Synchronized
        fun observe(
            permissions: DevicePermissions,
            preferences: SearchPreferences,
        ) {
            val next = decisions.value.toMutableMap()
            SearchSource.entries.filter(SearchSource::requiresSearchAccess).forEach { source ->
                val decision = next[source].afterAccessCheck(granted = permissions.canSearch(source, preferences))
                if (decision == null) {
                    next.remove(source)
                } else {
                    next[source] = decision
                }
            }
            save(next)
        }

        @Synchronized
        fun deny(source: SearchSource) {
            save(decisions.value + (source to SearchAccessDecision.Denied))
        }

        private fun save(next: Map<SearchSource, SearchAccessDecision>) {
            val previous = decisions.value
            if (previous == next) return
            storage.edit {
                (previous.keys + next.keys).forEach { source ->
                    if (previous[source] != next[source]) putString(source.name, next[source]?.name)
                }
            }
            decisions.value = next
        }
    }
