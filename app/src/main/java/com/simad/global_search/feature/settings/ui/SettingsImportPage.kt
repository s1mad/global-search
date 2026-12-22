package com.simad.global_search.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.R
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.presentation.importSummary
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.editorFooterModifier
import com.simad.global_search.ui.components.AdviceAction
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsImportPage(
    state: SettingsUiState,
    review: SettingsImport.Ready,
    onBack: () -> Unit,
    onApply: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onSkipFolder: (String) -> Unit,
) {
    val context = LocalContext.current
    val summary = remember(context, state.preferences, state.device.calendars, review) { state.importSummary(context, review) }
    val unchanged = summary.changes.isEmpty() && review.selectedFolders.isEmpty()
    val primaryLabel = when {
        !unchanged -> R.string.settings_import_replace
        summary.folders.any { it.offerAccess } -> R.string.cancel
        else -> R.string.alias_done
    }
    val list = rememberLazyListState()
    LaunchedEffect(review.revision) {
        if (review.revision > 0) list.scrollToItem(0)
    }
    SettingsPageLayout(title = stringResource(R.string.import_review), onBack = onBack, inputPage = true) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = AppDimensions.SettingsSideInset, vertical = AppDimensions.SettingsGroupGap),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
        ) {
            if (review.revision > 0) {
                item {
                    AdviceCard(
                        text = stringResource(R.string.import_access_changed),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(bottom = AppDimensions.SettingsGroupGap),
                    )
                }
            }
            if (unchanged && summary.warnings.isEmpty() && summary.folders.isEmpty()) {
                item { AdviceCard(text = stringResource(R.string.import_no_changes)) }
            }
            itemsIndexed(summary.warnings) { _, warning ->
                AdviceCard(text = warning, modifier = Modifier.padding(bottom = AppDimensions.SettingsGroupGap))
            }
            itemsIndexed(summary.folders, key = { _, folder -> folder.uri }) { _, folder ->
                AdviceCard(
                    text = folder.message,
                    primary = if (folder.offerAccess) AdviceAction(stringResource(R.string.import_choose_folder)) { onSelectFolder(folder.uri) } else null,
                    secondary = if (folder.offerAccess) AdviceAction(stringResource(R.string.import_skip_folder)) { onSkipFolder(folder.uri) } else null,
                    modifier = Modifier.padding(bottom = AppDimensions.SettingsGroupGap),
                )
            }
            itemsIndexed(summary.changes) { index, change ->
                SettingsElement(
                    title = change.title,
                    subtitle = stringResource(R.string.import_comparison, change.current, change.replacement),
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    action = null,
                    shape = SettingsElementShape.inGroup(index, summary.changes.size),
                )
            }
        }
        SettingsActions(
            secondary = if (unchanged) null else stringResource(R.string.cancel),
            primary = stringResource(primaryLabel),
            onSecondary = onBack,
            onPrimary = if (unchanged) onBack else onApply,
            modifier = editorFooterModifier,
        )
    }
}
