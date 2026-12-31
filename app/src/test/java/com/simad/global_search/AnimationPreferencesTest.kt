package com.simad.global_search

import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationPreferencesTest {
    @Test
    fun thresholdIsStrictAndChargingOnlyAffectsTheBatteryCondition() {
        val settings = AnimationPreferences(
            lowBattery = true,
            powerSaver = true,
            automaticTypes = setOf(AnimationType.SEARCH_RESULTS),
        )

        assertFalse(settings.resolve(19, false, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertTrue(settings.resolve(20, false, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertTrue(settings.resolve(21, false, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertTrue(settings.resolve(19, true, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertFalse(settings.resolve(95, true, true).isEnabled(AnimationType.SEARCH_RESULTS))
        assertFalse(settings.resolve(19, true, true).isEnabled(AnimationType.SEARCH_RESULTS))
        assertTrue(settings.resolve(null, false, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertFalse(settings.copy(applyWhilePluggedIn = true).resolve(19, true, false).isEnabled(AnimationType.SEARCH_RESULTS))
        assertTrue(settings.resolve(19, false, true).isEnabled(AnimationType.TEXT))
    }

    @Test
    fun batteryAndSaverSubscriptionsRequireAnEnabledAutomaticTarget() {
        val settings = AnimationPreferences(
            lowBattery = true,
            powerSaver = true,
            automaticTypes = setOf(AnimationType.BACK_PREVIEW),
        )
        assertTrue(settings.requiresBattery)
        assertTrue(settings.requiresPowerSaver)
        assertFalse(settings.copy(lowBattery = false).requiresBattery)
        assertFalse(settings.copy(powerSaver = false).requiresPowerSaver)

        val masterOff = settings.copy(enabled = false)
        val noTargets = settings.copy(manualTypes = setOf(AnimationType.TEXT))
        for (inactive in listOf(masterOff, noTargets)) {
            assertFalse(inactive.requiresBattery)
            assertFalse(inactive.requiresPowerSaver)
            assertFalse(inactive.resolve(3, false, true).isAutomaticallyDisabled(AnimationType.BACK_PREVIEW))
        }
    }

    @Test
    fun manualSettingsWinAndCanBeRestoredAfterTurningTheMasterSwitchBackOn() {
        val initial = SearchPreferences(animation = AnimationPreferences(lowBattery = true))
        val manualOff = SettingsChanges.apply(initial, SettingsEvent.ManualAnimation(AnimationType.TEXT, false))
        val ignoredAutoEdit = SettingsChanges.apply(manualOff, SettingsEvent.AutomaticAnimation(AnimationType.TEXT, false))
        assertEquals(manualOff, ignoredAutoEdit)
        assertTrue(AnimationType.TEXT in manualOff.animation.automaticTypes)
        assertFalse(manualOff.animation.resolve(19, false, false).isEnabled(AnimationType.TEXT))
        assertFalse(manualOff.animation.resolve(19, false, false).isAutomaticallyDisabled(AnimationType.TEXT))

        val masterOff = SettingsChanges.apply(manualOff, SettingsEvent.AnimationsEnabled(false))
        assertTrue(AnimationType.entries.none(masterOff.animation.resolve(25, false, false)::isEnabled))
        val masterOn = SettingsChanges.apply(masterOff, SettingsEvent.AnimationsEnabled(true))
        assertEquals(manualOff, masterOn)
        assertTrue(masterOn.animation.resolve(25, false, false).isEnabled(AnimationType.SEARCH_RESULTS))

        val manualOn = SettingsChanges.apply(masterOn, SettingsEvent.ManualAnimation(AnimationType.TEXT, true))
        assertTrue(manualOn.animation.resolve(19, false, false).isAutomaticallyDisabled(AnimationType.TEXT))
        assertTrue(manualOn.animation.resolve(25, false, false).isEnabled(AnimationType.TEXT))
    }
}
