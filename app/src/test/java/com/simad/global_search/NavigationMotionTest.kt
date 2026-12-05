package com.simad.global_search

import com.simad.global_search.ui.navigation.backMotion
import com.simad.global_search.ui.navigation.exitBackMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationMotionTest {
    @Test
    fun previewFollowsBothEdgesAndReturnsToRestOnCancel() {
        val left = pose(progress = 1f, fromRight = false)
        val right = pose(progress = 1f, fromRight = true)
        assertEquals(0.93f, left.scale, 0.0001f)
        assertEquals(left.scale, right.scale, 0f)
        assertTrue(left.x > 0f)
        assertEquals(left.x, -right.x, 0f)
        assertEquals(left.y, right.y, 0f)
        assertTrue(left.y > 0f)
        val cancelled = pose(progress = 0f, fromRight = true)
        assertEquals(1f, cancelled.scale, 0f)
        assertEquals(0f, cancelled.x, 0f)
        assertEquals(0f, cancelled.y, 0f)
    }

    @Test
    fun completedBackMovesThePagePastTheRightEdgeFromEitherSide() {
        listOf(false, true).forEach { fromRight ->
            val preview = pose(progress = 1f, fromRight = fromRight)
            assertEquals(preview, exitBackMotion(motion = preview, progress = 0f, width = 1080f))
            val exit = exitBackMotion(motion = preview, progress = 1f, width = 1080f)
            assertEquals(preview.scale, exit.scale, 0f)
            assertEquals(0f, exit.y, 0f)
            assertTrue(exit.x - 540f * exit.scale >= 540f)
        }
    }

    private fun pose(
        progress: Float,
        fromRight: Boolean,
    ) = backMotion(
        progress = progress,
        width = 1080f,
        height = 2400f,
        touchDeltaY = 500f,
        fromRight = fromRight,
        edgeGap = 24f,
        maxTravelY = 96f,
    )
}
