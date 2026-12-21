package com.simad.global_search

import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.files.FileIndexScope
import com.simad.global_search.data.files.FileIndexSnapshot
import com.simad.global_search.feature.search.engine.SearchConfiguration
import com.simad.global_search.feature.search.engine.SearchCoordinator
import com.simad.global_search.feature.search.engine.SearchSession
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.providers.files.FilesSearchProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock

@OptIn(ExperimentalCoroutinesApi::class)
class FilesSearchProviderTest {
    @Test
    fun unchangedRefreshSkipsRankingButNewAccessStillPublishes() = runTest {
        val scope = FileIndexScope(FileAccessMode.SHARED_STORAGE)
        val snapshots = MutableStateFlow(FileIndexSnapshot(access = scope, generation = 7))
        val provider = FilesSearchProvider(snapshots, Clock.systemUTC())
        val request = SearchRequest("invoice", SearchNormalizer.normalize("invoice"), MatchOptions())
        val updates = mutableListOf<Long?>()
        backgroundScope.launch { provider.updates(request).collect { updates += it.indexGeneration } }
        runCurrent()
        snapshots.value = snapshots.value.start(scope)
        runCurrent()
        snapshots.value = snapshots.value.copy(loading = false)
        runCurrent()
        snapshots.value = snapshots.value.start(FileIndexScope())
        runCurrent()
        assertEquals(listOf(7L, 8L), updates)
    }

    @Test
    fun generalSearchPublishesTheSharedStorageIndexWithoutWaiting() = runTest {
        val index = FileIndexSnapshot(access = FileIndexScope(FileAccessMode.SHARED_STORAGE), generation = 7)
        val provider = FilesSearchProvider(MutableStateFlow(index), Clock.systemUTC())
        val coordinator = SearchCoordinator(setOf(provider), StandardTestDispatcher(testScheduler))
        val session = SearchSession(
            input = SearchInput.start("invoice"),
            configuration = SearchConfiguration(enabled = setOf(SearchSource.FILES), matching = MatchOptions()),
        )
        val result = backgroundScope.async { coordinator.search(flowOf(session)).first() }

        runCurrent()

        assertTrue(result.isCompleted)
        val files = result
            .await()
            .state.providers
            .getValue(SearchSource.FILES)
        assertEquals(SearchProviderPhase.Ready, files.phase)
        assertEquals(index.generation, files.indexGeneration)
    }
}
