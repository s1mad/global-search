package com.simad.global_search

import androidx.compose.ui.unit.dp
import com.simad.global_search.feature.search.ui.animations.expressionConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressionConnectionTest {
    @Test
    fun answerGrowsBeforeTheSharedCornersRoundAndTheGapOpens() {
        val closed = expressionConnection(reveal = 0f)
        val growing = expressionConnection(reveal = 0.35f)
        val rounding = expressionConnection(reveal = 0.75f)
        val separating = expressionConnection(reveal = 0.92f)
        val joined = expressionConnection(reveal = 1f)

        assertEquals(0f, closed.answerHeight)
        assertTrue(growing.answerHeight > 0f && growing.answerHeight < rounding.answerHeight)
        assertEquals(0.dp, growing.fieldBottomCorner)
        assertEquals(0.dp, growing.answerTopCorner)
        assertEquals(0.dp, growing.gap)
        assertEquals(0f, growing.separation)
        assertEquals(1f, rounding.answerHeight)
        assertEquals(rounding.fieldBottomCorner, rounding.answerTopCorner)
        assertTrue(rounding.answerTopCorner > growing.answerTopCorner)
        assertTrue(rounding.answerTopCorner < separating.answerTopCorner)
        assertEquals(0.dp, rounding.gap)
        assertEquals(0f, rounding.separation)
        assertEquals(rounding.answerHeight, separating.answerHeight)
        assertEquals(joined.answerTopCorner, separating.answerTopCorner)
        assertTrue(separating.gap > rounding.gap && separating.gap < joined.gap)
    }

    @Test
    fun theSettledFieldAndAnswerKeepTheSmallSharedCorners() {
        val joined = expressionConnection(reveal = 1f)

        assertEquals(6.dp, joined.fieldBottomCorner)
        assertEquals(6.dp, joined.answerTopCorner)
        assertEquals(2.dp, joined.gap)
    }
}
