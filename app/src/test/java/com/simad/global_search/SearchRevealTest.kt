package com.simad.global_search

import com.simad.global_search.ui.theme.AppMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRevealTest {
    @Test
    fun slowFrameDoesNotSkipTheReveal() {
        val first = AppMotion.searchRevealStep(0f, 16_000_000L, 1f)
        val delayed = AppMotion.searchRevealStep(first, 231_000_000L, 1f)
        assertTrue(AppMotion.searchReveal(delayed) > AppMotion.searchReveal(first))
        assertTrue(AppMotion.searchReveal(delayed) < 0.5f)
        assertEquals(1f, AppMotion.searchRevealStep(0.98f, 16_000_000L, 1f), 0f)
    }

    @Test
    fun revealRespectsSystemAnimationScale() {
        assertEquals(1f, AppMotion.searchRevealStep(0f, 16_000_000L, 0f), 0f)
        assertEquals(
            AppMotion.searchRevealStep(0f, 16_000_000L, 1f),
            AppMotion.searchRevealStep(0f, 32_000_000L, 2f),
            0f,
        )
    }
}
