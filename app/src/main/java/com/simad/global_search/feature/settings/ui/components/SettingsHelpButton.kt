package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsHelpButton(
    title: String,
    text: String,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.size(AppDimensions.ActionMinHeight)) {
        AppSymbol(
            painter = painterResource(R.drawable.ic_settings_help),
            contentDescription = stringResource(R.string.help_about, title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) InfoDialog(title = title, text = text, dismiss = { open = false })
}
