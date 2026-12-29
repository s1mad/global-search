package com.simad.global_search.feature.settings.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.theme.AppDimensions

@Composable
private fun SettingsSectionHeading(
    @StringRes title: Int,
) {
    AnimatedText(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = AppDimensions.ScreenInset, vertical = AppDimensions.SettingsHeadingInset).semantics { heading() },
    )
}

internal fun SettingsListScope.settingsHeading(
    @StringRes title: Int,
    separated: Boolean = false,
) {
    settingsBlock(key = "heading:$title", separated = separated) {
        SettingsSectionHeading(title)
    }
}

@Composable
internal fun SettingsMessage(
    @StringRes text: Int,
) {
    AdviceCard(text = stringResource(text))
}
