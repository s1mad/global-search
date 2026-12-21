package com.simad.global_search.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun scaledIconSize(
    size: Dp = AppDimensions.MenuActionIconSize,
    maximum: Dp = AppDimensions.SymbolLimit,
): Dp = (size * LocalDensity.current.fontScale.coerceAtLeast(1f)).coerceAtMost(maximum)

@Composable
internal fun AppSymbol(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = AppDimensions.MenuActionIconSize,
    maximum: Dp = AppDimensions.SymbolLimit,
) {
    Icon(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier.size(scaledIconSize(size, maximum)),
        tint = tint,
    )
}
