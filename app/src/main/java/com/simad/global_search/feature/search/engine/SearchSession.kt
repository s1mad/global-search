package com.simad.global_search.feature.search.engine

import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultOrigin
import com.simad.global_search.feature.search.model.SearchState
import com.simad.global_search.feature.search.model.includesSearchSource

internal data class SearchConfiguration(
    val enabled: Set<SearchSource>,
    val matching: MatchOptions,
    val showSettingsOnHome: Boolean = true,
)

internal data class SearchSession(
    val input: SearchInput,
    val configuration: SearchConfiguration,
    val inputRevision: Long = 0,
) {
    fun includes(candidate: SearchSource): Boolean = candidate in configuration.enabled &&
        (input.parsed.source == null || input.parsed.source in configuration.enabled) && input.parsed.source.includesSearchSource(candidate)

    fun emptyState() = SearchState(
        query = input.parsed.query,
        sourceFilter = input.parsed.source,
        providers = configuration.enabled.filter(::includes).associateWith { SearchProviderSnapshot(SearchProviderPhase.Pending) },
    )
}

internal data class SearchUpdate(
    val session: SearchSession,
    val state: SearchState,
) {
    fun forSession(next: SearchSession): SearchState {
        if (session == next) return state
        val pending = SearchUpdate(next, next.emptyState()).keepPendingSectionsFrom(this)
        val sameFilter = session.input.parsed.source == next.input.parsed.source && session.configuration == next.configuration
        return pending.state.copy(query = state.query.takeIf { sameFilter } ?: pending.state.query)
    }

    fun keepPendingSectionsFrom(previous: SearchUpdate): SearchUpdate {
        if (state.pendingSources.isEmpty() || session.configuration != previous.session.configuration) return this
        val sameFilter = session.input.parsed.source == previous.session.input.parsed.source
        val hasQuery = session.input.parsed.query
            .isNotBlank()
        val shared = state.providers.mapValues { (source, snapshot) ->
            if (snapshot.phase != SearchProviderPhase.Pending) return@mapValues snapshot
            val old = previous.state.providers[source] ?: return@mapValues snapshot
            val origin = old.origin ?: SearchResultOrigin(previous.state.query, previous.session.input.parsed.source)
            val sameQuery = origin.query == session.input.parsed.query && source != SearchSource.CALCULATOR
            if (!sameFilter && !sameQuery) return@mapValues snapshot
            val emptyAgenda = source == SearchSource.CALENDAR && origin.query.isBlank() && old.phase == SearchProviderPhase.Ready
            val displayed = old.displayed ?: emptyList<SearchResult>().takeIf { emptyAgenda } ?: return@mapValues snapshot
            val retained = if (hasQuery) {
                displayed
            } else {
                session.resultsForBlankQuery(source, displayed) ?: return@mapValues snapshot
            }
            snapshot.copy(displayed = retained, origin = origin, indexGeneration = old.indexGeneration, indexIssue = old.indexIssue)
        }
        return copy(state = state.copy(providers = shared))
    }
}

private fun SearchSession.resultsForBlankQuery(
    source: SearchSource,
    displayed: List<SearchResult>,
): List<SearchResult>? = when (source) {
    SearchSource.APPS, SearchSource.CALENDAR -> {
        displayed
    }

    SearchSource.SETTINGS -> {
        displayed
            .takeIf { input.parsed.source == null && configuration.showSettingsOnHome }
            ?.filter { (it.action as? OpenAppSetting)?.setting == SettingId.MAIN.id }
            ?.takeIf { it.isNotEmpty() }
    }

    else -> {
        null
    }
}

internal fun SearchPreferences.searchConfiguration() = SearchConfiguration(
    enabled = enabled,
    showSettingsOnHome = showSettingsOnHome,
    matching = MatchOptions(
        transliteration = transliteration,
        fuzzy = fuzzy,
    ),
)
