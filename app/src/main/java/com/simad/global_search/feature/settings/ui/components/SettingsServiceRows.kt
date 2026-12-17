package com.simad.global_search.feature.settings.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsServiceHeading(
    @StringRes title: Int,
) {
    AnimatedText(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = AppDimensions.CardInset, vertical = AppDimensions.ItemGap),
    )
}
