package com.simad.global_search

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.engine.SearchConfiguration
import com.simad.global_search.feature.search.engine.SearchCoordinator
import com.simad.global_search.feature.search.engine.SearchSession
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchCoordinatorTest {
    private val all = SearchConfiguration(
        SearchSource.entries.toSet(),
        MatchOptions(),
    )

    private fun provider(
        source: SearchSource,
        block: suspend (SearchRequest) -> Unit = {},
    ) = object : SearchProvider {
        override val source = source

        override fun search(request: SearchRequest) = flow {
            block(request)
            emit(
                listOf(
                    SearchResult(
                        source.name,
                        request.query,
                        "",
                        source,
                        1,
                        ResultAction.Copy(request.query),
                    ),
                ),
            )
        }
    }

    @Test
    fun explicitSourceRunsOnlyThatSourceAndPreservesThePayload() = runTest {
        val coordinator = SearchCoordinator(
            SearchSource.entries.map { provider(it) }.toSet(),
            StandardTestDispatcher(testScheduler),
        )
        val states = coordinator
            .search(
                flowOf(
                    SearchSession(
                        input = SearchInput.start("apps: camera"),
                        configuration = all,
                    ),
                ),
            ).map { it.state }
            .toList()
        assertEquals(
            setOf(SearchSource.APPS),
            states.last().sections.keys,
        )
        assertEquals(
            "camera",
            states.last().query,
        )
        assertEquals(
            SearchSource.APPS,
            states.last().sourceFilter,
        )
    }

    @Test
    fun calculatorIncludesOnlyEnabledConversionSources() = runTest {
        val coordinator = SearchCoordinator(
            SearchSource.entries.map { provider(it) }.toSet(),
            StandardTestDispatcher(testScheduler),
        )
        val input = SearchInput.start("calc: 20 cm in m")
        val full = coordinator
            .search(
                flowOf(SearchSession(input = input, configuration = all)),
            ).map { it.state }
            .toList()
            .last()
        assertEquals(
            setOf(
                SearchSource.CALCULATOR,
                SearchSource.CONVERTER,
            ),
            full.sections.keys,
        )
        val limited = coordinator
            .search(
                flowOf(
                    SearchSession(
                        input = input,
                        configuration = all.copy(
                            enabled = all.enabled - SearchSource.CONVERTER,
                        ),
                    ),
                ),
            ).map { it.state }
            .toList()
            .last()
        assertEquals(
            setOf(SearchSource.CALCULATOR),
            limited.sections.keys,
        )
    }

    @Test
    fun disabledOrdinaryPrefixFallsBackToEnabledSources() = runTest {
        val coordinator = SearchCoordinator(
            SearchSource.entries.map { provider(it) }.toSet(),
            StandardTestDispatcher(testScheduler),
        )
        val enabled = setOf(
            SearchSource.APPS,
            SearchSource.FILES,
        )
        val last = coordinator
            .search(
                flowOf(
                    SearchSession(
                        input = SearchInput.start("settings: Ada"),
                        configuration = all.copy(enabled = enabled),
                    ),
                ),
            ).map { it.state }
            .toList()
            .last()
        assertNull(last.sourceFilter)
        assertEquals(
            enabled,
            last.sections.keys,
        )
        assertEquals(
            "Ada",
            last.query,
        )
    }

    @Test
    fun disabledProtectedPrefixStaysScopedWithoutRunningOtherProviders() = runTest {
        val coordinator = SearchCoordinator(
            SearchSource.entries.map { provider(it) }.toSet(),
            StandardTestDispatcher(testScheduler),
        )
        val enabled = setOf(
            SearchSource.APPS,
            SearchSource.FILES,
        )
        val last = coordinator
            .search(
                flowOf(
                    SearchSession(
                        input = SearchInput.start("contacts: Ada"),
                        configuration = all.copy(enabled = enabled),
                    ),
                ),
            ).map { it.state }
            .toList()
            .last()
        assertEquals(SearchSource.CONTACTS, last.sourceFilter)
        assertTrue(last.sections.isEmpty())
        assertEquals(
            "Ada",
            last.query,
        )
    }

    @Test
    fun repeatedEquivalentConfigurationDoesNotRestartProviders() = runTest {
        var started = 0
        val coordinator = SearchCoordinator(
            setOf(provider(SearchSource.APPS) { started++ }),
            StandardTestDispatcher(testScheduler),
        )
        val settings = MutableSharedFlow<SearchConfiguration>(replay = 1)
        settings.emit(all)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator
                .search(
                    settings.map {
                        SearchSession(
                            input = SearchInput.start("camera"),
                            configuration = it,
                        )
                    },
                ).collect()
        }
        runCurrent()
        settings.emit(all.copy(enabled = all.enabled.toSet()))
        runCurrent()
        assertEquals(
            1,
            started,
        )
    }

    @Test
    fun changingMatchingOptionsRestartsWithTheNewOptions() = runTest {
        val seen = mutableListOf<MatchOptions>()
        val coordinator = SearchCoordinator(
            setOf(provider(SearchSource.APPS) { seen += it.options }),
            StandardTestDispatcher(testScheduler),
        )
        val settings = MutableStateFlow(all)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator
                .search(
                    settings.map {
                        SearchSession(
                            input = SearchInput.start("camera"),
                            configuration = it,
                        )
                    },
                ).collect()
        }
        runCurrent()
        settings.value = all.copy(
            matching = MatchOptions(
                false,
                FuzzyMode.OFF,
            ),
        )
        runCurrent()
        assertEquals(
            listOf(
                all.matching,
                settings.value.matching,
            ),
            seen,
        )
    }

    @Test
    fun aSlowCollectorReceivesTheLatestResultsFromEverySource() = runTest {
        val filesReady = CompletableDeferred<Unit>()
        val calendarReady = CompletableDeferred<Unit>()
        val collectorReady = CompletableDeferred<Unit>()
        val coordinator = SearchCoordinator(
            setOf(
                provider(SearchSource.APPS),
                provider(SearchSource.FILES) { filesReady.await() },
                provider(SearchSource.CALENDAR) { calendarReady.await() },
            ),
            StandardTestDispatcher(testScheduler),
        )
        val session = SearchSession(input = SearchInput.start("camera"), configuration = all)
        val states = mutableListOf<SearchState>()
        backgroundScope.launch {
            coordinator.search(flowOf(session)).collect {
                states += it.state
                collectorReady.await()
            }
        }
        runCurrent()
        assertEquals(setOf(SearchSource.APPS), states.single().sections.keys)

        filesReady.complete(Unit)
        runCurrent()
        calendarReady.complete(Unit)
        runCurrent()
        collectorReady.complete(Unit)
        runCurrent()

        assertEquals(2, states.size)
        assertEquals(setOf(SearchSource.APPS, SearchSource.FILES, SearchSource.CALENDAR), states.last().sections.keys)
        assertTrue(states.last().pendingSources.isEmpty())
    }

    @Test
    fun theHomeScreenWaitsForAppsBeforePublishingOtherSources() = runTest {
        val appsReady = CompletableDeferred<Unit>()
        val calendarReady = CompletableDeferred<Unit>()
        val coordinator = SearchCoordinator(
            setOf(
                provider(SearchSource.APPS) { appsReady.await() },
                provider(SearchSource.CALENDAR) { calendarReady.complete(Unit) },
            ),
            StandardTestDispatcher(testScheduler),
        )
        val states = mutableListOf<SearchState>()
        backgroundScope.launch {
            coordinator.search(flowOf(SearchSession(input = SearchInput(), configuration = all))).collect { states += it.state }
        }
        runCurrent()
        assertTrue(calendarReady.isCompleted)
        assertTrue(states.isEmpty())

        appsReady.complete(Unit)
        runCurrent()
        assertEquals(setOf(SearchSource.APPS, SearchSource.CALENDAR), states.single().sections.keys)
    }

    @Test
    fun replacingTheQueryCancelsPendingSourcesAndPublishesOnlyCurrentResults() = runTest {
        val cancelled = mutableListOf<String>()
        val files = provider(SearchSource.FILES) { request ->
            try {
                delay(100)
            } finally {
                if (!currentCoroutineContext().isActive) cancelled += request.query
            }
        }
        val coordinator = SearchCoordinator(
            setOf(files),
            StandardTestDispatcher(testScheduler),
        )
        val input = MutableStateFlow(SearchInput.start("old"))
        val states = mutableListOf<SearchState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator
                .search(
                    input.map { SearchSession(input = it, configuration = all) },
                ).collect { states += it.state }
        }
        runCurrent()
        for (query in listOf("first edit", "second edit", "new")) {
            input.value = input.value.changeQuery(query)
            runCurrent()
        }
        advanceTimeBy(100)
        runCurrent()
        assertEquals(
            listOf("old", "first edit", "second edit"),
            cancelled,
        )
        assertEquals(
            listOf("new"),
            states.flatMap { it.sections[SearchSource.FILES].orEmpty() }.map { it.title },
        )
    }

    @Test
    fun pendingAndFailedSourcesDoNotReturnResultsFromThePreviousQuery() = runTest {
        val permissionCheck = CompletableDeferred<Unit>()
        val files = provider(SearchSource.FILES) { request ->
            if (request.query == "new") {
                permissionCheck.await()
                throw SecurityException("revoked")
            }
        }
        val coordinator = SearchCoordinator(
            setOf(provider(SearchSource.APPS), files),
            StandardTestDispatcher(testScheduler),
        )
        val input = MutableStateFlow(SearchInput.start("old"))
        val states = mutableListOf<SearchState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.search(input.map { SearchSession(input = it, configuration = all) }).collect { states += it.state }
        }
        runCurrent()
        assertEquals(
            "old",
            states
                .last()
                .sections
                .getValue(SearchSource.FILES)
                .single()
                .title,
        )
        input.value = input.value.changeQuery("new")
        runCurrent()
        assertTrue(SearchSource.FILES in states.last().pendingSources)
        assertFalse(SearchSource.FILES in states.last().sections)
        permissionCheck.complete(Unit)
        runCurrent()
        val settled = states.last()
        assertEquals(setOf(SearchSource.FILES), settled.errors)
        assertFalse(SearchSource.FILES in settled.sections)
        assertEquals(
            "new",
            settled.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
    }
}
