package com.simad.global_search.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalLeftHanded

internal fun gridShape(
    row: Int,
    rows: Int,
    column: Int,
    cells: Int,
): RoundedCornerShape = gridShape(
    openAbove = row == 0,
    openBelow = row == rows - 1,
    openStart = column == 0,
    openEnd = column == cells - 1,
)

internal fun gridShape(
    openAbove: Boolean,
    openBelow: Boolean,
    openStart: Boolean,
    openEnd: Boolean,
): RoundedCornerShape {
    fun corner(outer: Boolean) = if (outer) AppDimensions.GroupOuterCorner else AppDimensions.GroupInnerCorner

    return RoundedCornerShape(
        topStart = corner(openAbove && openStart),
        topEnd = corner(openAbove && openEnd),
        bottomStart = corner(openBelow && openStart),
        bottomEnd = corner(openBelow && openEnd),
    )
}

internal fun actionShape(
    index: Int,
    count: Int,
    radius: Dp = AppDimensions.ActionOuterCorner,
) = RoundedCornerShape(
    topStart = if (index == 0) radius else AppDimensions.ActionInnerCorner,
    bottomStart = if (index == 0) radius else AppDimensions.ActionInnerCorner,
    topEnd = if (index == count - 1) radius else AppDimensions.ActionInnerCorner,
    bottomEnd = if (index == count - 1) radius else AppDimensions.ActionInnerCorner,
)

@Composable
internal fun HandedActionRow(
    count: Int,
    modifier: Modifier = Modifier,
    minHeight: Dp = AppDimensions.ActionMinHeight,
    action: @Composable (index: Int, modifier: Modifier, shape: Shape) -> Unit,
) {
    val handAtStart = rankStartsAtLayoutStart(LocalLeftHanded.current, LocalLayoutDirection.current)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
    ) {
        val buttonModifier = Modifier.weight(1f).heightIn(min = minHeight)
        repeat(count) { slot ->
            val index = if (handAtStart) count - 1 - slot else slot
            key(index) {
                action(index, buttonModifier, actionShape(index = slot, count = count))
            }
        }
    }
}

@Composable
internal fun SettingsActions(
    secondary: String? = null,
    primary: String,
    onSecondary: () -> Unit = {},
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryEnabled: Boolean = true,
    primaryEnabled: Boolean = true,
    minHeight: Dp = AppDimensions.ActionMinHeight,
    secondaryModifier: @Composable (Shape) -> Modifier = { Modifier },
    primaryModifier: @Composable (Shape) -> Modifier = { Modifier },
) {
    HandedActionRow(count = if (secondary == null) 1 else 2, modifier = modifier, minHeight = minHeight) { index, buttonModifier, shape ->
        val padding = PaddingValues(horizontal = AppDimensions.CardInset)
        if (index == 0 && secondary != null) {
            FilledTonalButton(
                onClick = onSecondary,
                modifier = buttonModifier.then(secondaryModifier(shape)),
                enabled = secondaryEnabled,
                shape = shape,
                contentPadding = padding,
            ) {
                AnimatedText(text = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Button(
                onClick = onPrimary,
                modifier = buttonModifier.then(primaryModifier(shape)),
                enabled = primaryEnabled,
                shape = shape,
                contentPadding = padding,
            ) {
                AnimatedText(text = primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
