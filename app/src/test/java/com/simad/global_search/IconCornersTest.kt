package com.simad.global_search

import com.simad.global_search.core.settings.IconCorners
import org.junit.Assert.assertEquals
import org.junit.Test

class IconCornersTest {
    @Test
    fun keepsTheSavedRadiusWithinBounds() {
        assertEquals(16.8f, IconCorners.restoreRadius(16.8f), 0.001f)
        assertEquals(0f, IconCorners.restoreRadius(-10f), 0.001f)
        assertEquals(40f, IconCorners.restoreRadius(100f), 0.001f)
    }

    @Test
    fun nonFiniteRadiiRestoreTheDefault() {
        assertEquals(16.8f, IconCorners.restoreRadius(Float.NaN), 0.001f)
        assertEquals(16.8f, IconCorners.restoreRadius(Float.POSITIVE_INFINITY), 0.001f)
    }
}
