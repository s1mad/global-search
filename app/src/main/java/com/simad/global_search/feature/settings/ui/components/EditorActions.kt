package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

internal val editorFooterModifier = Modifier
    .fillMaxWidth()
    .padding(
        start = AppDimensions.ScreenInset,
        end = AppDimensions.ScreenInset,
        top = AppDimensions.SettingsGroupGap,
    )

@Composable
internal fun EditorPrimaryAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    minHeight: Dp = AppDimensions.ActionMinHeight,
) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = editorFooterModifier.heightIn(min = minHeight),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = colors.surfaceContainerHigh,
            disabledContentColor = colors.outline,
        ),
    ) {
        AnimatedText(text = label)
    }
}
