package com.simad.global_search

import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.settings.Usage
import com.simad.global_search.feature.search.providers.apps.UsageRanking
import org.junit.Assert.*
import org.junit.Test

class UsageRankingTest {
    @Test
    fun recentFrequentLaunchesWinWithinTheSameMatchTier() {
        val now = 100L * 86_400_000
        assertTrue(
            UsageRanking.boost(
                Usage(
                    20,
                    now,
                ),
                now,
            ) >
                UsageRanking.boost(
                    Usage(
                        1,
                        now - 90L * 86_400_000,
                    ),
                    now,
                ),
        )
        assertEquals(
            0,
            UsageRanking.boost(
                null,
                now,
            ),
        )
        assertTrue(
            UsageRanking.boost(
                Usage(
                    1_000_000,
                    now,
                ),
                now,
            ) <= 99,
        )
    }

    @Test
    fun usageNeverOverridesExactness() {
        val query = SearchNormalizer.normalize("tele")
        val exact = SearchRanker.score(
            SearchDocument.create(
                "exact",
                listOf("Tele"),
            ),
            query,
        )
        val prefix = SearchRanker.score(
            SearchDocument.create(
                "prefix",
                listOf("Telegram"),
            ),
            query,
        )
        assertTrue(
            exact > prefix +
                UsageRanking.boost(
                    Usage(
                        1_000_000,
                        1,
                    ),
                    1,
                ),
        )
    }
}
