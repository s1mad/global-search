package com.simad.global_search.feature.search.ui.animations

import com.simad.global_search.core.search.SearchSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRevealSpaceTest {
    @Test
    fun allSectionsWithEnteringHeadingsWaitForRoom() {
        val groups = SearchRevealGroups(
            visible = setOf("apps heading", "app", "web heading", "web tile", "file"),
            arrivingSections = setOf(SearchSource.APPS, SearchSource.WEB),
            groupedArrivals = listOf("apps heading", "app", "web heading", "web tile"),
            sections = mapOf(
                "apps heading" to SearchSource.APPS,
                "app" to SearchSource.APPS,
                "web heading" to SearchSource.WEB,
                "web tile" to SearchSource.WEB,
                "file" to SearchSource.FILES,
            ),
        )
        val partlyBlocked = SearchRevealSpace(lazyOf(groups)) { it != "web tile" }
        val allClear = SearchRevealSpace(lazyOf(groups)) { true }

        assertFalse(partlyBlocked.canReveal("app", setOf("app")))
        assertFalse(partlyBlocked.canReveal("web heading", emptySet()))
        assertTrue(partlyBlocked.canReveal("file", emptySet()))
        assertTrue(allClear.canReveal("app", setOf("app")))
        assertTrue(allClear.canReveal("web heading", emptySet()))
    }

    @Test
    fun visibleCohortWaitsTogetherWithoutWaitingForOffscreenTiles() {
        val groups = SearchRevealGroups(
            visible = setOf("tile A", "tile B"),
            arrivingSections = emptySet(),
            groupedArrivals = emptyList(),
            sections = emptyMap(),
        )
        val cohort = setOf("tile A", "tile B", "offscreen tile")
        val oneClear = SearchRevealSpace(lazyOf(groups)) { it == "tile A" }
        val visibleClear = SearchRevealSpace(lazyOf(groups)) { it != "offscreen tile" }

        assertFalse(oneClear.canReveal("tile A", cohort))
        assertTrue(visibleClear.canReveal("tile A", cohort))
        assertTrue(visibleClear.canReveal("tile B", cohort))
    }
}
