package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphVisibilityTest {
    @Test
    fun keepsDepartingAndArrivingGlyphsMonotoneWhenTheResizingInkPassesThrough() {
        val bounds = Rect(14f, 0f, 24f, 16f)
        val left = Rect(0f, 0f, 12f, 14f)
        val right = Rect(26f, 4f, 34f, 14f)
        for ((start, end) in listOf(left to right, right to left)) {
            val outgoing = requireNotNull(GlyphVisibility.duringResize(bounds, start, end, fadesOut = true))
            val incoming = requireNotNull(GlyphVisibility.duringResize(bounds, start, end, fadesOut = false))
            val samples = (0..100).map { it / 100f }

            assertEquals(1f, outgoing.at(0f), 0f)
            assertEquals(0f, outgoing.at(0.5f), 0f)
            assertEquals(0f, outgoing.at(1f), 0f)
            assertEquals(0f, incoming.at(0f), 0f)
            assertEquals(0f, incoming.at(0.5f), 0f)
            assertEquals(1f, incoming.at(1f), 0f)
            assertTrue(samples.map(outgoing::at).zipWithNext().all { (first, second) -> first >= second })
            assertTrue(samples.map(incoming::at).zipWithNext().all { (first, second) -> first <= second })
        }
    }

    @Test
    fun leavesAnUnmatchedGlyphAloneWhenNeitherPositionNorTimingIntersects() {
        val bounds = Rect(14f, 0f, 24f, 16f)

        assertNull(GlyphVisibility.duringResize(bounds, Rect(0f, 17f, 12f, 31f), Rect(26f, 17f, 34f, 27f), fadesOut = true))
        assertNull(GlyphVisibility.duringResize(bounds, Rect(0f, 6f, 4f, 10f), Rect(20f, 26f, 24f, 30f), fadesOut = true))
    }
}
