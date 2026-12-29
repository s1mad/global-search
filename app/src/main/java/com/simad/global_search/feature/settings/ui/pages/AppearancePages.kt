package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.AppearanceColors
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsIconPreview
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.ThemeChoices
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.components.settingsHeading

internal fun appearancePage(): SettingsPage = listPage(SettingsSection.APPEARANCE) {
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.HAND.id),
            action = {
                SettingsElementAction.Switch(state.preferences.leftHanded) { enabled ->
                    onEvent(SettingsEvent.LeftHanded(enabled))
                }
            },
        )
    }
    val themes = Appearance.entries.associateWith { mode ->
        SettingsCatalog.item(SettingsSlot.ThemeMode.option(mode))
    }
    settingsBlock(key = SettingsSlot.ThemeMode.name, separated = true, targets = themes.values.toList()) {
        ThemeChoices(options = themes, selected = state.preferences.appearance) { onEvent(SettingsEvent.Theme(it)) }
    }
    settingsHeading(R.string.color_palette, separated = true)
    settingsBlock(key = SettingsSlot.ThemeColors.name, targets = SettingsCatalog.palettes.values.toList()) {
        AppearanceColors(options = SettingsCatalog.palettes, selected = state.preferences.palette.effective()) { onEvent(SettingsEvent.Palette(it)) }
    }
    settingsBlock(key = SettingsSlot.IconPreview.name, separated = true) {
        SettingsIconPreview(iconSize = state.iconSize.toInt(), cornerRadius = state.iconCornerRadius)
    }
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ICON_SIZE.id),
            subtitle = {
                stringResource(
                    R.string.dimension_dp,
                    state.iconSize.toInt().toString(),
                )
            },
            action = {
                SettingsElementAction.Slider(
                    value = state.iconSize,
                    valueRange = IconCorners.sizeRange,
                    steps = IconCorners.SIZE_STEPS,
                    onValueChange = { onEvent(SettingsEvent.PreviewIconSize(it)) },
                    onValueChangeFinished = { onEvent(SettingsEvent.CommitIconSize) },
                )
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.ICON_CORNERS.id),
            subtitle = {
                stringResource(
                    R.string.dimension_dp,
                    state.iconCornerRadius.toString().removeSuffix(".0"),
                )
            },
            action = {
                SettingsElementAction.Slider(
                    value = state.iconCornerRadius,
                    valueRange = IconCorners.radiusRange,
                    steps = IconCorners.RADIUS_STEPS,
                    onValueChange = { onEvent(SettingsEvent.PreviewIconCornerRadius(it)) },
                    onValueChangeFinished = { onEvent(SettingsEvent.CommitIconCornerRadius) },
                )
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.ResetIcons.name),
            subtitle = {
                stringResource(R.string.icon_defaults, IconCorners.DEFAULT_SIZE, IconCorners.DEFAULT_RADIUS.toString())
            },
            action = { SettingsElementAction.Chevron(onClick = onResetIconsClick) },
        )
    }
    animationSettings()
}
