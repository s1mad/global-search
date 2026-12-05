package com.simad.global_search.feature.search.engine

import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.di.CpuDispatcher
import com.simad.global_search.feature.search.engine.SearchEngine
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningReduce
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class SearchCoordinator
    @Inject
    constructor(
        private val providers: Set<@JvmSuppressWildcards SearchProvider>,
        @CpuDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        internal fun search(sessions: Flow<SearchSession>): Flow<SearchUpdate> = sessions
            .distinctUntilChanged()
            .flatMapLatest { session ->
                val (input, configuration) = session
                val source = session.source
                val query = input.parsed.query
                val request = SearchRequest(
                    query = query,
                    term = SearchNormalizer.normalize(query),
                    options = configuration.matching,
                    sourceFilter = source,
                    showSettingsOnHome = configuration.showSettingsOnHome,
                )
                val active = providers.filter { provider ->
                    session.includes(candidate = provider.source)
                }
                SearchEngine
                    .search(
                        request = request,
                        providers = active,
                        dispatcher = dispatcher,
                    ).filterNot { state ->
                        SearchSource.APPS in state.pendingSources ||
                            (state.isSearching && state.pendingSources.size == active.size)
                    }.map {
                        SearchUpdate(
                            session = session,
                            state = it.copy(sourceFilter = source),
                        )
                    }
            }.runningReduce { previous, next ->
                next.keepPendingSectionsFrom(previous)
            }.flowOn(dispatcher)
    }
