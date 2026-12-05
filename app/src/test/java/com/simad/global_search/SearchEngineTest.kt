package com.simad.global_search

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.engine.SearchEngine
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchEngineTest {
    @Test
    fun arithmeticAnalysisIsPublishedEvenWithoutResultRows() = runTest {
        val analysis = SearchAnalysis.Calculator(recognized = true, problem = CalculationProblem.DIVISION_BY_ZERO)
        val calculator = object : SearchProvider {
            override val source = SearchSource.CALCULATOR

            override fun search(request: SearchRequest): Flow<List<SearchResult>> = emptyFlow()

            override fun updates(request: SearchRequest) = flowOf(SearchProviderUpdate(emptyList(), analysis))
        }
        val snapshot = SearchEngine
            .search(request("1/0"), listOf(calculator), StandardTestDispatcher(testScheduler))
            .last()
            .providers
            .getValue(SearchSource.CALCULATOR)
        assertEquals(SearchProviderPhase.Ready, snapshot.phase)
        assertEquals(analysis, snapshot.analysis)
        assertNull(snapshot.displayed)
    }

    @Test
    fun synchronousAppRankingRunsOnTheWorkerBeforeItsFirstSuspension() = runBlocking {
        val caller = Thread.currentThread()
        val worker = java.util.concurrent.Executors
            .newSingleThreadExecutor()
            .asCoroutineDispatcher()
        try {
            var observed: Thread? = null
            val apps = provider(SearchSource.APPS) {
                observed = Thread.currentThread()
                emit(
                    listOf(
                        result(
                            "app",
                            SearchSource.APPS,
                        ),
                    ),
                )
            }
            val state = SearchEngine
                .search(
                    request("camera"),
                    listOf(apps),
                    worker,
                ).toList()
                .last()
            assertNotNull(observed)
            assertNotEquals(
                caller,
                observed,
            )
            assertEquals(
                "app",
                state.sections[SearchSource.APPS]!!.single().id,
            )
        } finally {
            worker.close()
        }
    }

    private fun request(query: String) = SearchRequest(
        query,
        SearchNormalizer.normalize(query),
        MatchOptions(),
    )

    private fun result(
        id: String,
        source: SearchSource,
    ) = SearchResult(
        id,
        id,
        "",
        source,
        1,
        ResultAction.Copy(id),
    )

    private fun provider(
        source: SearchSource,
        block: suspend FlowCollector<List<SearchResult>>.(SearchRequest) -> Unit,
    ) = object : SearchProvider {
        override val source = source

        override fun search(request: SearchRequest) = flow { block(request) }
    }

    @Test
    fun fastProvidersAppearBeforeSlowProviders() = runTest {
        val fast = provider(SearchSource.APPS) {
            emit(
                listOf(
                    result(
                        "fast",
                        SearchSource.APPS,
                    ),
                ),
            )
        }
        val slow = provider(SearchSource.FILES) {
            delay(1000)
            emit(
                listOf(
                    result(
                        "slow",
                        SearchSource.FILES,
                    ),
                ),
            )
        }
        val states = mutableListOf<SearchState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SearchEngine
                .search(
                    request("test"),
                    listOf(
                        fast,
                        slow,
                    ),
                    StandardTestDispatcher(testScheduler),
                ).collect {
                    states += it
                }
        }
        runCurrent()
        assertTrue(states.last().sections.containsKey(SearchSource.APPS))
        assertFalse(states.last().sections.containsKey(SearchSource.FILES))
        advanceTimeBy(1000)
        runCurrent()
        assertEquals(
            setOf(
                SearchSource.APPS,
                SearchSource.FILES,
            ),
            states.last().sections.keys,
        )
    }

    @Test
    fun appSnapshotDoesNotFlashAnEmptyGridOrRepeatIdenticalResults() = runTest {
        val fast = provider(SearchSource.APPS) {
            val app = listOf(
                result(
                    "fast",
                    SearchSource.APPS,
                ),
            )
            emit(app)
            emit(app)
        }
        val empty = provider(SearchSource.FILES) { emit(emptyList()) }
        val states = SearchEngine
            .search(
                request("test"),
                listOf(
                    empty,
                    fast,
                ),
                StandardTestDispatcher(testScheduler),
            ).toList()
        assertEquals(
            1,
            states.map { it.sections }.distinct().size,
        )
        assertEquals(
            "fast",
            states
                .last()
                .sections[SearchSource.APPS]!!
                .single()
                .id,
        )
        assertTrue(states.last().pendingSources.isEmpty())
    }

    @Test
    fun providerFailureDoesNotCancelOtherSources() = runTest {
        val good = provider(SearchSource.APPS) {
            emit(
                listOf(
                    result(
                        "good",
                        SearchSource.APPS,
                    ),
                ),
            )
        }
        val bad = provider(SearchSource.FILES) { throw SecurityException("revoked") }
        val states = mutableListOf<SearchState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SearchEngine
                .search(
                    request("test"),
                    listOf(
                        good,
                        bad,
                    ),
                    StandardTestDispatcher(testScheduler),
                ).collect {
                    states += it
                }
        }
        runCurrent()
        assertEquals(
            "good",
            states
                .last()
                .sections[SearchSource.APPS]!!
                .single()
                .id,
        )
        assertEquals(
            setOf(SearchSource.FILES),
            states.last().errors,
        )
    }

    @Test
    fun emptyProviderCollectionStillEmitsTheRequestedQuery() = runTest {
        val states = SearchEngine
            .search(
                request("empty"),
                emptyList(),
                StandardTestDispatcher(testScheduler),
            ).toList()
        assertEquals(
            listOf(SearchState("empty")),
            states,
        )
    }

    @Test
    fun sourceCanRemoveAndReplaceItsPreviousResults() = runTest {
        val apps = provider(SearchSource.APPS) {
            emit(
                listOf(
                    result(
                        "app",
                        SearchSource.APPS,
                    ),
                ),
            )
        }
        val files = provider(SearchSource.FILES) {
            emit(
                listOf(
                    result(
                        "old-file",
                        SearchSource.FILES,
                    ),
                ),
            )
            delay(10)
            emit(emptyList())
            emit(emptyList())
            delay(10)
            emit(
                listOf(
                    result(
                        "new-file",
                        SearchSource.FILES,
                    ),
                ),
            )
        }
        val states = SearchEngine
            .search(
                request("files"),
                listOf(
                    files,
                    apps,
                ),
                StandardTestDispatcher(testScheduler),
            ).toList()
        assertTrue(
            states.any {
                it.sections.containsKey(SearchSource.FILES) &&
                    it.sections[SearchSource.FILES]!!.isEmpty()
            },
        )
        assertEquals(
            1,
            states.count {
                it.sections.containsKey(SearchSource.FILES) &&
                    it.sections[SearchSource.FILES]!!.isEmpty()
            },
        )
        assertEquals(
            listOf("new-file"),
            states.last().sections[SearchSource.FILES]!!.map { it.id },
        )
        assertTrue(states.all { it.sections[SearchSource.APPS]!!.single().id == "app" })
        assertEquals(
            "old-file",
            states
                .first { it.sections[SearchSource.FILES]?.isNotEmpty() == true }
                .sections[SearchSource.FILES]!!
                .single()
                .id,
        )
    }

    @Test
    fun synchronousProviderConstructionFailureIsIsolated() = runTest {
        val failing = object : SearchProvider {
            override val source = SearchSource.CONTACTS

            override fun search(request: SearchRequest): Flow<List<SearchResult>> = throw SecurityException("revoked")
        }
        val good = provider(SearchSource.FILES) {
            delay(10)
            emit(
                listOf(
                    result(
                        "file",
                        SearchSource.FILES,
                    ),
                ),
            )
        }
        val states = SearchEngine
            .search(
                request("query"),
                listOf(
                    failing,
                    good,
                ),
                StandardTestDispatcher(testScheduler),
            ).toList()
        assertEquals(
            setOf(SearchSource.CONTACTS),
            states.last().errors,
        )
        assertEquals(
            "file",
            states
                .last()
                .sections[SearchSource.FILES]!!
                .single()
                .id,
        )
    }

    @Test
    fun aCancelledProviderDoesNotBecomeASearchError() = runTest {
        val cancelled = provider(SearchSource.APPS) {
            emit(
                listOf(
                    result(
                        "app",
                        SearchSource.APPS,
                    ),
                ),
            )
            throw CancellationException("cancelled")
        }
        val good = provider(SearchSource.FILES) {
            delay(10)
            emit(
                listOf(
                    result(
                        "file",
                        SearchSource.FILES,
                    ),
                ),
            )
        }
        val states = SearchEngine
            .search(
                request("query"),
                listOf(
                    cancelled,
                    good,
                ),
                StandardTestDispatcher(testScheduler),
            ).toList()
        assertTrue(states.all { it.errors.isEmpty() })
        assertEquals(
            setOf(
                SearchSource.APPS,
                SearchSource.FILES,
            ),
            states.last().sections.keys,
        )
    }

    @Test
    fun stoppingCollectionCancelsAllActiveProviders() = runTest {
        val stopped = mutableSetOf<SearchSource>()
        val sources = listOf(
            SearchSource.APPS,
            SearchSource.FILES,
            SearchSource.CONTACTS,
        )
        val providers = sources.map { source ->
            provider(source) {
                try {
                    emit(
                        listOf(
                            result(
                                source.name,
                                source,
                            ),
                        ),
                    )
                    awaitCancellation()
                } finally {
                    stopped += source
                }
            }
        }
        val states = mutableListOf<SearchState>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SearchEngine
                .search(
                    request("query"),
                    providers,
                    StandardTestDispatcher(testScheduler),
                ).collect {
                    states += it
                }
        }
        runCurrent()
        assertEquals(
            sources.toSet(),
            states.last().sections.keys,
        )
        job.cancelAndJoin()
        assertEquals(
            sources.toSet(),
            stopped,
        )
        assertTrue(states.all { it.errors.isEmpty() })
    }

    @Test
    fun simultaneousSourceUpdatesDoNotLoseOtherSections() = runTest {
        val sources = listOf(
            SearchSource.FILES,
            SearchSource.CONTACTS,
            SearchSource.CALENDAR,
        )
        repeat(1000) { iteration ->
            val gate = CompletableDeferred<Unit>()
            val started = java.util.concurrent.atomic
                .AtomicInteger()
            val providers = sources.map { source ->
                provider(source) {
                    if (started.incrementAndGet() == sources.size) gate.complete(Unit)
                    gate.await()
                    emit(
                        listOf(
                            result(
                                source.name,
                                source,
                            ),
                        ),
                    )
                }
            }
            val states = SearchEngine
                .search(
                    request("parallel"),
                    providers,
                    Dispatchers.Default,
                ).toList()
            states.zipWithNext().forEach { (previous, next) ->
                assertTrue(
                    "iteration=$iteration lost an emitted section",
                    next.sections.keys.containsAll(previous.sections.keys),
                )
            }
            assertEquals(
                "iteration=$iteration",
                sources.toSet(),
                states.last().sections.keys,
            )
            for (source in sources) {
                assertEquals(
                    source.name,
                    states
                        .last()
                        .sections[source]!!
                        .single()
                        .id,
                )
            }
            assertTrue(states.all { it.query == "parallel" && it.errors.isEmpty() })
        }
    }
}
