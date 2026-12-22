package com.simad.global_search.feature.settings.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.settings.presentation.ImportedAccess
import com.simad.global_search.feature.settings.presentation.ImportedAccessItem
import com.simad.global_search.feature.settings.presentation.ImportedAccessStatus
import com.simad.global_search.feature.settings.presentation.SelectedFolder
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.editorFooterModifier
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsImportAccessPage(
    state: SettingsUiState,
    access: ImportedAccess,
    onBack: () -> Unit,
    onSkip: (ImportedAccessItem) -> Unit,
    onRequest: (ImportedAccessItem) -> Unit,
) {
    val context = LocalContext.current
    SettingsPageLayout(title = stringResource(R.string.import_access_title), onBack = onBack, inputPage = true) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = AppDimensions.SettingsSideInset, vertical = AppDimensions.SettingsGroupGap),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
        ) {
            itemsIndexed(access.items) { index, item ->
                val label = when (item) {
                    is ImportedAccessItem.Folder -> SelectedFolder(item.uri, false, index + 1).label(context)
                    is ImportedAccessItem.Source -> stringResource(if (item.source == SearchSource.FILES) R.string.file_access_shared else item.source.title)
                }
                val granted = when (item) {
                    is ImportedAccessItem.Folder -> item.uri in state.device.permissions.readableFolders && item.uri in state.preferences.folders
                    is ImportedAccessItem.Source -> if (item.source == SearchSource.FILES) state.device.permissions.sharedStorage else state.sourceAvailable(item.source)
                }
                val status = access.statuses[item]
                val subtitle = when {
                    granted -> R.string.import_permission_granted
                    status == ImportedAccessStatus.WrongFolder -> R.string.import_permission_wrong_folder
                    status != null -> R.string.import_permission_not_granted
                    else -> R.string.import_permission_needed
                }
                SettingsElement(
                    title = label,
                    subtitle = stringResource(subtitle),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    action = null,
                    shape = SettingsElementShape.inGroup(index, access.items.size),
                    help = {
                        if (granted) {
                            AppSymbol(painterResource(R.drawable.symbol_check), contentDescription = null)
                        } else {
                            Row {
                                if (status == null) {
                                    ImportAccessIcon(R.drawable.symbol_close, stringResource(R.string.import_permission_skip, label)) { onSkip(item) }
                                }
                                val icon = if (status == null) R.drawable.symbol_open_in_new else R.drawable.symbol_retry
                                val description = when {
                                    status != null -> R.string.import_permission_retry
                                    item is ImportedAccessItem.Folder -> R.string.import_permission_choose
                                    else -> R.string.import_permission_allow
                                }
                                ImportAccessIcon(icon, stringResource(description, label)) { onRequest(item) }
                            }
                        }
                    },
                )
            }
        }
        SettingsActions(
            secondary = null,
            primary = stringResource(R.string.alias_done),
            onSecondary = {},
            onPrimary = onBack,
            modifier = editorFooterModifier,
        )
    }
}

@Composable
private fun ImportAccessIcon(
    @DrawableRes symbol: Int,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        AppSymbol(painterResource(symbol), contentDescription = label)
    }
}
