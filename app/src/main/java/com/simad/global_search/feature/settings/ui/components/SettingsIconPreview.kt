package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.ui.components.AppTileIcon
import com.simad.global_search.ui.components.TileSearchElement
import com.simad.global_search.ui.theme.LocalIconCornerRadius
import com.simad.global_search.ui.theme.LocalIconSize

@Composable
internal fun SettingsIconPreview(
    iconSize: Int,
    cornerRadius: Float,
) {
    val context = LocalContext.current
    val component = remember(context) { context.packageManager.getLaunchIntentForPackage(context.packageName)?.component }
    CompositionLocalProvider(
        LocalIconSize provides iconSize,
        LocalIconCornerRadius provides cornerRadius,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.width(110.dp),
            ) {
                if (component != null) {
                    TileSearchElement(
                        title = stringResource(R.string.app_name),
                        icon = { size -> AppTileIcon(component = component, size = size) },
                        onClick = null,
                    )
                }
            }
        }
    }
}
