package com.simad.global_search.feature.settings.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsServicePreset(
    service: SearchService,
    target: SettingsItem,
    onAdd: () -> Unit,
) {
    val label = target.title.resolve(LocalContext.current)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimensions.CardInset),
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchServiceBadge(service = service, title = label)
        AnimatedText(text = label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        val addLabel = stringResource(R.string.add_named_service_preset, label)
        val colors = ButtonDefaults.filledTonalButtonColors()
        val highlight = settingsTargetHighlight(target.id)?.value ?: 0f
        FilledTonalButton(
            modifier = Modifier.settingsTarget(target.id).semantics { contentDescription = addLabel },
            onClick = onAdd,
            colors = colors.copy(containerColor = lerp(colors.containerColor, MaterialTheme.colorScheme.primary, highlight)),
        ) {
            AnimatedText(stringResource(R.string.add_service_preset))
        }
    }
}

@Composable
internal fun SettingsServiceHeading(
    @StringRes title: Int,
) {
    AnimatedText(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 6.dp),
    )
}
