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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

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
internal fun SettingsActions(
    secondary: String,
    primary: String,
    onSecondary: () -> Unit,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryEnabled: Boolean = true,
    primaryEnabled: Boolean = true,
    minHeight: Dp = AppDimensions.ActionMinHeight,
    secondaryModifier: @Composable (Shape) -> Modifier = { Modifier },
    primaryModifier: @Composable (Shape) -> Modifier = { Modifier },
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
    ) {
        val buttonModifier = Modifier.weight(1f).heightIn(min = minHeight)
        val secondaryShape = actionShape(index = 0, count = 2)
        val primaryShape = actionShape(index = 1, count = 2)
        FilledTonalButton(
            onClick = onSecondary,
            modifier = buttonModifier.then(secondaryModifier(secondaryShape)),
            enabled = secondaryEnabled,
            shape = secondaryShape,
            contentPadding = PaddingValues(horizontal = AppDimensions.CardInset),
        ) {
            AnimatedText(
                text = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Button(
            onClick = onPrimary,
            modifier = buttonModifier.then(primaryModifier(primaryShape)),
            enabled = primaryEnabled,
            shape = primaryShape,
            contentPadding = PaddingValues(horizontal = AppDimensions.CardInset),
        ) {
            AnimatedText(
                text = primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
