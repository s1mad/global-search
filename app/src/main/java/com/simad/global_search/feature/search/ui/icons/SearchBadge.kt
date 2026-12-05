package com.simad.global_search.feature.search.ui.icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SearchBadge(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color = if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    corner: Dp = AppDimensions.BadgeCorner,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    if (onClick == null) {
        Surface(modifier = modifier, shape = shape, color = containerColor, contentColor = contentColor) {
            Box(contentAlignment = Alignment.Center) { content() }
        }
    } else {
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = containerColor,
                disabledContentColor = contentColor,
            ),
            content = content,
        )
    }
}
