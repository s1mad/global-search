package com.simad.global_search.feature.settings.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.animatedGroupedRowShape
import com.simad.global_search.ui.components.gridShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.fixedPalette
import com.simad.global_search.ui.theme.motionColorAsState
import com.simad.global_search.ui.theme.searchPalette

@Composable
internal fun ThemeChoices(
    options: Map<Appearance, SettingsItem>,
    selected: Appearance,
    choose: (Appearance) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
    ) {
        options.keys.forEachIndexed { index, mode ->
            AppearanceChoice(
                item = options.getValue(mode),
                selected = selected == mode,
                row = 0,
                rows = 1,
                column = index,
                columns = options.size,
                onClick = { choose(mode) },
                modifier = Modifier.weight(1f).heightIn(min = AppDimensions.SettingsControlRowHeight),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = AppDimensions.SettingsControlInset),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedText(
                        text = options.getValue(mode).title.resolve(LocalContext.current),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppearanceColors(
    options: Map<ThemePalette, SettingsItem>,
    selected: ThemePalette,
    choose: (ThemePalette) -> Unit,
) {
    val context = LocalContext.current
    val wallpaper = remember(context, LocalConfiguration.current) {
        searchPalette(
            context = context,
            palette = ThemePalette.SYSTEM,
            dark = false,
        )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(AppDimensions.PaletteTitleGap),
    ) {
        AnimatedText(
            text = stringResource(R.string.color_palette),
            modifier = Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.PaletteRowGap),
        ) {
            options.keys.chunked(3).forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
                ) {
                    row.forEachIndexed { index, palette ->
                        AppearanceChoice(
                            item = options.getValue(palette),
                            selected = selected == palette,
                            row = rowIndex,
                            rows = (options.size + 2) / 3,
                            column = index,
                            columns = 3,
                            onClick = { choose(palette) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.heightIn(min = AppDimensions.PaletteOptionHeight).padding(horizontal = AppDimensions.SettingsControlInset),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(
                                    AppDimensions.PaletteLabelGap,
                                    Alignment.CenterVertically,
                                ),
                            ) {
                                val scheme = if (palette == ThemePalette.SYSTEM) {
                                    wallpaper
                                } else {
                                    fixedPalette(
                                        palette = palette,
                                        dark = false,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(AppDimensions.PaletteSwatchGap),
                                ) {
                                    listOf(
                                        scheme.primary,
                                        scheme.tertiary,
                                    ).forEach { swatch ->
                                        Surface(
                                            modifier = Modifier.size(AppDimensions.PaletteSwatchSize),
                                            shape = CircleShape,
                                            color = swatch,
                                        ) {}
                                    }
                                }
                                AnimatedText(
                                    text = options.getValue(palette).title.resolve(context),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceChoice(
    item: SettingsItem,
    selected: Boolean,
    row: Int,
    rows: Int,
    column: Int,
    columns: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val color by motionColorAsState(
        AnimationType.APPEARANCE,
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainer,
        animationSpec = tween(220),
        label = "appearanceChoiceColor",
    )
    val shape = animatedGroupedRowShape(
        shape = if (selected) {
            RoundedCornerShape(AppDimensions.GroupOuterCorner)
        } else {
            gridShape(row = row, rows = rows, column = column, cells = columns)
        },
    )
    Surface(
        modifier = modifier.settingsTarget(item.id, shape).clip(shape).selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        shape = shape,
        color = color,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        content = content,
    )
}
