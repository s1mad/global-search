package com.simad.global_search.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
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
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsImportAccessPage(
    state: SettingsUiState,
    access: ImportedAccess,
    onBack: () -> Unit,
    onRequest: (ImportedAccessItem) -> Unit,
) {
    val context = LocalContext.current
    SettingsPageLayout(title = stringResource(R.string.import_access_title), onBack = onBack, inputPage = true) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = AppDimensions.SettingsSideInset, vertical = AppDimensions.SettingsGroupGap),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
        ) {
            items(access.items.size) { index ->
                val item = access.items[index]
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
                    granted -> null
                    status == ImportedAccessStatus.WrongFolder -> stringResource(R.string.import_permission_wrong_folder)
                    status != null -> stringResource(R.string.import_permission_not_granted)
                    else -> null
                }
                val folder = item is ImportedAccessItem.Folder
                val grantDescription = stringResource(R.string.import_permission_granted)
                SettingsElement(
                    title = label,
                    subtitle = subtitle,
                    action = null,
                    shape = SettingsElementShape.inGroup(index, access.items.size),
                    endInset = AppDimensions.CardInset,
                    modifier = Modifier.semantics(mergeDescendants = granted) {
                        liveRegion = LiveRegionMode.Polite
                        if (granted) stateDescription = grantDescription
                    },
                    help = {
                        ImportAccessAction(
                            granted = granted,
                            label = stringResource(if (folder) R.string.search_access_choose_folder else R.string.import_permission_grant),
                            description = stringResource(if (folder) R.string.import_permission_choose else R.string.import_permission_allow, label),
                            onClick = { onRequest(item) },
                        )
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
private fun ImportAccessAction(
    granted: Boolean,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(0.48f).heightIn(min = AppDimensions.ActionMinHeight),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (granted) {
            Surface(
                modifier = Modifier.size(AppDimensions.ActionMinHeight),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AppSymbol(painterResource(R.drawable.symbol_check), contentDescription = null)
                }
            }
        } else {
            FilledTonalButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.ActionMinHeight).semantics { contentDescription = description },
                shape = RoundedCornerShape(AppDimensions.GroupOuterCorner - AppDimensions.CardInset),
                contentPadding = PaddingValues(horizontal = AppDimensions.CardInset, vertical = AppDimensions.SettingsGroupGap),
            ) {
                AnimatedText(text = label, style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center))
            }
        }
    }
}
