package com.simad.global_search.feature.search.engine

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResultOrigin
import com.simad.global_search.feature.search.model.SearchState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object SearchEngine {
    fun search(
        request: SearchRequest,
        providers: Collection<SearchProvider>,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): Flow<SearchState> = channelFlow {
        val emission = Mutex()
        val origin = SearchResultOrigin(request.query, request.sourceFilter)
        var results = SearchState(
            query = request.query,
            providers = providers.associate { it.source to SearchProviderSnapshot(SearchProviderPhase.Pending) },
        )

        suspend fun publish(
            source: SearchSource,
            snapshot: SearchProviderSnapshot,
        ) {
            if (results.providers[source] == snapshot) return
            results = results.copy(providers = results.providers + (source to snapshot))
            send(results)
        }

        if (SearchSource.APPS !in results.providers) send(results)
        providers
            .sortedBy { it.source != SearchSource.APPS }
            .forEach { provider ->
                launch(
                    dispatcher,
                    start = if (provider.source == SearchSource.APPS) {
                        CoroutineStart.UNDISPATCHED
                    } else {
                        CoroutineStart.DEFAULT
                    },
                ) {
                    try {
                        provider.updates(request).distinctUntilChanged().collect { update ->
                            emission.withLock {
                                val showSection = update.results.isNotEmpty() || provider.source == SearchSource.APPS ||
                                    results.providers[provider.source]?.displayed != null
                                publish(
                                    source = provider.source,
                                    snapshot = SearchProviderSnapshot(
                                        phase = SearchProviderPhase.Ready,
                                        displayed = update.results.takeIf { showSection },
                                        analysis = update.analysis,
                                        indexGeneration = update.indexGeneration,
                                        indexIssue = update.indexIssue,
                                        origin = origin,
                                    ),
                                )
                            }
                        }
                        emission.withLock {
                            if (results.providers[provider.source]?.phase == SearchProviderPhase.Pending) {
                                publish(provider.source, SearchProviderSnapshot(SearchProviderPhase.Ready, origin = origin))
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emission.withLock {
                            val ready = results.providers[provider.source]?.takeIf { it.phase == SearchProviderPhase.Ready }
                            publish(provider.source, ready?.copy(phase = SearchProviderPhase.Failed, analysis = null) ?: SearchProviderSnapshot(SearchProviderPhase.Failed))
                        }
                    }
                }
            }
    }.flowOn(dispatcher)
}
