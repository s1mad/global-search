package com.simad.global_search

import com.simad.global_search.feature.search.ui.animations.settingsPulseFrame
import com.simad.global_search.feature.search.ui.gestures.SettingsPullState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPulseTest {
    @Test
    fun selectionHoldsAtNinetyPercentAndPulsesAgainAfterCancellation() {
        val state = SettingsPullState(threshold = 256f)
        state.begin()
        state.dragBy(pixels = 300f)
        val firstPulse = checkNotNull(state.completion)
        state.dragBy(pixels = -5.12f)
        assertEquals(1f, state.progress)
        assertSame(firstPulse, state.completion)
        state.dragBy(pixels = 256f * 0.90f - state.distance)
        assertEquals(1f, state.progress)
        assertSame(firstPulse, state.completion)
        state.dragBy(pixels = -1f)
        assertNull(state.completion)
        assertTrue(state.progress < 0.90f)
        state.confirm()
        assertFalse(state.confirmed)
        state.dragBy(pixels = 10f)
        assertNull(state.completion)
        state.dragBy(pixels = 20f)
        assertNotSame(firstPulse, checkNotNull(state.completion))
        state.dragBy(pixels = -20f)
        state.confirm()
        assertTrue(state.confirmed)
    }

    @Test
    fun theRingIsFlatWhenTheIconReturnsToItsRestingSize() {
        val start = settingsPulseFrame(phase = 0f)
        val peak = settingsPulseFrame(phase = 0.27f)
        val falling = settingsPulseFrame(phase = 0.75f)
        val settled = settingsPulseFrame(phase = 1f)
        assertEquals(1f, start.scale)
        assertEquals(1f, start.amplitude)
        assertTrue(peak.scale > falling.scale && falling.scale > settled.scale)
        assertTrue(start.amplitude > peak.amplitude && peak.amplitude > falling.amplitude)
        assertEquals(1f, settled.scale)
        assertEquals(0f, settled.amplitude)
    }
}
