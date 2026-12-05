package com.simad.global_search

import com.simad.global_search.core.settings.IconCorners
import org.junit.Assert.assertEquals
import org.junit.Test

class IconCornersTest {
    @Test
    fun legacyCornersPreserveTheExistingAppearance() {
        assertEquals(
            16.8f,
            IconCorners.restore(
                null,
                28,
                60,
            ),
            0.001f,
        )
        assertEquals(
            20.16f,
            IconCorners.restore(
                null,
                28,
                72,
            ),
            0.001f,
        )
        assertEquals(
            16.8f,
            IconCorners.restore(
                16.8,
                28,
                80,
            ),
            0.001f,
        )
        assertEquals(
            16.8f,
            IconCorners.restore(
                16.8,
                28,
                40,
            ),
            0.001f,
        )
    }

    @Test
    fun invalidAndOversizedCornersAreBounded() {
        assertEquals(
            16.8f,
            IconCorners.restore(
                Double.NaN,
                28,
                60,
            ),
            0.001f,
        )
        assertEquals(
            16.8f,
            IconCorners.restore(
                Double.POSITIVE_INFINITY,
                28,
                60,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            IconCorners.restore(
                -10.0,
                28,
                60,
            ),
            0.001f,
        )
        assertEquals(
            40f,
            IconCorners.restore(
                100.0,
                28,
                60,
            ),
            0.001f,
        )
    }
}
