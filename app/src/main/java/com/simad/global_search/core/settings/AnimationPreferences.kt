package com.simad.global_search.core.settings

import kotlinx.serialization.Serializable

@Serializable
enum class AnimationType {
    SEARCH_RESULTS,
    TEXT,
    PANELS,
    PAGE_TRANSITIONS,
    BACK_PREVIEW,
    APPEARANCE,
}

private val allAnimationTypes = AnimationType.entries.toSet()

@Serializable
data class AnimationPreferences(
    val enabled: Boolean = true,
    val manualTypes: Set<AnimationType> = allAnimationTypes,
    val automaticTypes: Set<AnimationType> = allAnimationTypes,
    val lowBattery: Boolean = false,
    val powerSaver: Boolean = false,
    val batteryThreshold: Int = 20,
    val applyWhilePluggedIn: Boolean = false,
) {
    private val hasAutomaticTargets: Boolean
        get() = enabled && automaticTypes.any(manualTypes::contains)

    internal val requiresBattery: Boolean
        get() = lowBattery && hasAutomaticTargets

    internal val requiresPowerSaver: Boolean
        get() = powerSaver && hasAutomaticTargets

    internal fun resolve(
        batteryPercent: Int?,
        pluggedIn: Boolean,
        powerSaverActive: Boolean,
    ): AnimationPolicy {
        if (!enabled) return AnimationPolicy(emptySet())
        val lowCharge = requiresBattery && batteryPercent != null && batteryPercent < batteryThreshold &&
            (applyWhilePluggedIn || !pluggedIn)
        val automatic = lowCharge || (requiresPowerSaver && powerSaverActive)
        val disabledTypes = if (automatic) manualTypes.intersect(automaticTypes) else emptySet()
        return AnimationPolicy(enabledTypes = manualTypes - disabledTypes, automaticallyDisabledTypes = disabledTypes)
    }

    internal companion object {
        const val MIN_THRESHOLD = 5
        const val MAX_THRESHOLD = 50
        const val THRESHOLD_STEP = 5
        const val SLIDER_STEPS = (MAX_THRESHOLD - MIN_THRESHOLD) / THRESHOLD_STEP - 1

        fun normalizeThreshold(value: Int): Int {
            val bounded = value.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
            return (bounded + THRESHOLD_STEP / 2) / THRESHOLD_STEP * THRESHOLD_STEP
        }
    }
}

internal data class AnimationPolicy(
    private val enabledTypes: Set<AnimationType>,
    private val automaticallyDisabledTypes: Set<AnimationType> = emptySet(),
) {
    fun isEnabled(type: AnimationType): Boolean = type in enabledTypes

    fun isAutomaticallyDisabled(type: AnimationType): Boolean = type in automaticallyDisabledTypes
}
