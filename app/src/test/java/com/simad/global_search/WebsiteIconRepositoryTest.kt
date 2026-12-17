package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.web.trackWebsiteIcons
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WebsiteIconRepositoryTest {
    @Test
    fun retriesOnlyTheFailedOriginAndSharesItsIconAcrossSearchTemplates() = runTest {
        val first = site("first", "shared.example")
        val second = site("second", "shared.example")
        val other = site("third", "other.example")
        val preferences = MutableStateFlow(SearchPreferences(searchServices = listOf(first, second, other)))
        val cacheReads = mutableListOf<String>()
        val downloads = mutableListOf<String>()
        val icons = trackWebsiteIcons(
            preferences = preferences,
            retryMillis = 1000,
            readCache = { origin ->
                cacheReads += origin.host
                null
            },
            fetch = { origin ->
                downloads += origin.host
                if (origin.host == "shared.example" && downloads.count { it == origin.host } == 1) null else origin.host
            },
        ).stateIn(backgroundScope, SharingStarted.Eagerly, emptyMap())

        runCurrent()
        assertEquals(mapOf(other.destination to "other.example"), icons.value)
        assertEquals(mapOf("other.example" to 1, "shared.example" to 1), cacheReads.groupingBy { it }.eachCount())
        assertEquals(mapOf("other.example" to 1, "shared.example" to 1), downloads.groupingBy { it }.eachCount())

        advanceTimeBy(999)
        runCurrent()
        assertEquals(2, downloads.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("other.example", "shared.example", "shared.example"), downloads.sorted())
        assertEquals(
            mapOf(first.destination to "shared.example", second.destination to "shared.example", other.destination to "other.example"),
            icons.value,
        )
        assertEquals(2, cacheReads.size)
    }

    @Test
    fun disablingInternetCancelsInFlightDownloadsAndStopsNewOnesUntilReenabled() = runTest {
        val first = site("first", "first.example")
        val second = site("second", "second.example")
        val enabled = SearchPreferences(searchServices = listOf(first))
        val preferences = MutableStateFlow(enabled)
        val requested = mutableListOf<String>()
        val cancelled = mutableListOf<String>()
        trackWebsiteIcons<String>(
            preferences = preferences,
            retryMillis = 1000,
            readCache = { null },
            fetch = { origin ->
                requested += origin.host
                try {
                    awaitCancellation()
                } finally {
                    cancelled += origin.host
                }
            },
        ).stateIn(backgroundScope, SharingStarted.Eagerly, emptyMap())

        runCurrent()
        assertEquals(listOf("first.example"), requested)
        preferences.value = enabled.copy(enabled = enabled.enabled - SearchSource.WEB)
        runCurrent()
        assertEquals(listOf("first.example"), cancelled)

        preferences.value = preferences.value.copy(searchServices = listOf(second))
        advanceTimeBy(3000)
        runCurrent()
        assertEquals(listOf("first.example"), requested)
        preferences.value = enabled.copy(searchServices = listOf(second))
        runCurrent()
        assertEquals(listOf("first.example", "second.example"), requested)
    }

    @Test
    fun cachedIconsRemainAvailableForAnArchivedServiceWithoutRequestingItsOrigin() = runTest {
        val archived = site("archived", "archived.example")
        val uncached = site("uncached", "uncached.example")
        val preferences = MutableStateFlow(SearchPreferences(previousSearchServices = listOf(archived, uncached)))
        val downloadOrigins = mutableListOf<String>()
        val icons = trackWebsiteIcons(
            preferences = preferences,
            retryMillis = 1000,
            readCache = { origin -> "cached".takeIf { origin.host == "archived.example" } },
            fetch = { origin ->
                downloadOrigins += origin.host
                null
            },
        ).stateIn(backgroundScope, SharingStarted.Eagerly, emptyMap())

        runCurrent()
        assertEquals(mapOf(archived.destination to "cached"), icons.value)
        assertTrue(downloadOrigins.isEmpty())
        preferences.value = preferences.value.copy(previousSearchServices = emptyList())
        runCurrent()
        assertTrue(icons.value.isEmpty())
        assertTrue(downloadOrigins.isEmpty())
    }

    private fun site(
        id: String,
        host: String,
    ) = SearchService(
        id = id,
        title = id,
        destination = SearchServiceDestination.Url("https://$host/$id?q={query}"),
        enabled = true,
    )
}
