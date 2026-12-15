package com.simad.global_search.feature.settings.ui.pages

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalAnimationPolicy

internal fun SettingsListScope.animationSettings() {
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ANIMATIONS.id),
            action = {
                SettingsElementAction.Switch(checked = preferences.animation.enabled) {
                    onEvent(SettingsEvent.AnimationsEnabled(it))
                }
            },
        )
        AnimationType.entries.forEach { type ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.ManualAnimation.option(type)),
                subtitle = {
                    if (LocalAnimationPolicy.current.isAutomaticallyDisabled(type)) {
                        stringResource(R.string.settings_animation_automatically_disabled)
                    } else {
                        null
                    }
                },
                action = {
                    val animation = preferences.animation
                    val editable = animation.enabled && !LocalAnimationPolicy.current.isAutomaticallyDisabled(type)
                    SettingsElementAction.Switch(
                        checked = editable && type in animation.manualTypes,
                        enabled = editable,
                    ) {
                        onEvent(SettingsEvent.ManualAnimation(type, it))
                    }
                },
            )
        }
    }

    animationHeading(R.string.settings_animation_automation)
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ANIMATIONS_POWER_SAVER.id),
            action = {
                SettingsElementAction.Switch(checked = preferences.animation.powerSaver) {
                    onEvent(SettingsEvent.PowerSaverAnimations(it))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ANIMATIONS_LOW_BATTERY.id),
            action = {
                SettingsElementAction.Switch(checked = preferences.animation.lowBattery) {
                    onEvent(SettingsEvent.LowBatteryAnimations(it))
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ANIMATIONS_BATTERY_THRESHOLD.id),
            subtitle = { stringResource(R.string.settings_animation_threshold_percent, state.animationBatteryThreshold) },
            action = {
                SettingsElementAction.Slider(
                    value = state.animationBatteryThreshold.toFloat(),
                    valueRange = AnimationPreferences.MIN_THRESHOLD.toFloat()..AnimationPreferences.MAX_THRESHOLD.toFloat(),
                    steps = AnimationPreferences.SLIDER_STEPS,
                    onValueChange = { onEvent(SettingsEvent.PreviewAnimationBatteryThreshold(it)) },
                    enabled = preferences.animation.lowBattery,
                    onValueChangeFinished = { onEvent(SettingsEvent.CommitAnimationBatteryThreshold) },
                )
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ANIMATIONS_ON_CHARGE.id),
            action = {
                val animation = preferences.animation
                SettingsElementAction.Switch(
                    checked = animation.applyWhilePluggedIn,
                    enabled = animation.lowBattery,
                ) {
                    onEvent(SettingsEvent.AnimationsWhilePluggedIn(it))
                }
            },
        )
    }

    animationHeading(R.string.settings_animation_automatic_types)
    settingsGroup {
        AnimationType.entries.forEach { type ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.AutomaticAnimation.option(type)),
                action = {
                    val animation = preferences.animation
                    val editable = animation.enabled && type in animation.manualTypes
                    SettingsElementAction.Switch(
                        checked = editable && type in animation.automaticTypes,
                        enabled = editable,
                    ) {
                        onEvent(SettingsEvent.AutomaticAnimation(type, it))
                    }
                },
            )
        }
    }
}

private fun SettingsListScope.animationHeading(
    @StringRes title: Int,
) {
    settingsBlock(key = "animation-heading:$title", separated = true) {
        Text(
            text = stringResource(title),
            modifier = Modifier.padding(horizontal = AppDimensions.ScreenInset).semantics { heading() },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}
