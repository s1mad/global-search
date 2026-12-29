package com.simad.global_search.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.presentation.selectedFolders
import com.simad.global_search.feature.settings.ui.components.LocalReorderViewport
import com.simad.global_search.feature.settings.ui.components.LocalSettingsArrival
import com.simad.global_search.feature.settings.ui.components.ReorderViewport
import com.simad.global_search.feature.settings.ui.components.SettingsArrival
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsHelpButton
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.rememberSettingsHighlight
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.screenBottomPadding
import com.simad.global_search.ui.navigation.LocalScreenActive
import com.simad.global_search.ui.theme.AppDimensions
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

@Composable
internal fun SettingsListDestination(
    state: SettingsUiState,
    page: SettingsPage.ListPage,
    onEvent: (SettingsEvent) -> Unit,
    onNavigate: (SettingsDestination) -> Unit,
    onBack: () -> Unit,
    targetSetting: String? = null,
    onSystemAction: (SettingsSystemAction) -> Unit,
) {
    var resetIcons by rememberSaveable(page.title) { mutableStateOf(false) }
    var clearActivity by rememberSaveable(page.title) { mutableStateOf<SettingsEvent.ClearActivity?>(null) }
    var pendingFolderUri by rememberSaveable(page.title) { mutableStateOf<String?>(null) }
    val content = page.bind(
        SettingsBindings(
            state = state,
            supportsSharedStorage = SharedStorageAccess.canRequest(LocalContext.current),
            onEvent = onEvent,
            onNavigate = onNavigate,
            onSystemAction = onSystemAction,
            onResetIconsClick = { resetIcons = true },
            onClearActivityClick = { clearActivity = it },
            onFolderRemoveClick = { pendingFolderUri = it },
        ),
    )
    SettingsListPage(title = page.title, help = page.help, onBack = onBack, targetKey = targetSetting, entries = content)
    if (resetIcons) {
        InfoDialog(
            title = stringResource(R.string.reset_icons),
            text = stringResource(R.string.reset_icons_confirm_message),
            dismiss = { resetIcons = false },
            confirmLabel = stringResource(R.string.reset_icons_confirm),
            confirm = { onEvent(SettingsEvent.ResetIcons) },
        )
    }
    clearActivity?.let { action ->
        val (title, message) = when (action) {
            SettingsEvent.ClearActivity.History -> R.string.clear_search_history to R.string.clear_search_history_message
            SettingsEvent.ClearActivity.LaunchStatistics -> R.string.clear_launch_statistics to R.string.clear_launch_statistics_message
        }
        InfoDialog(
            title = stringResource(title),
            text = stringResource(message),
            dismiss = { clearActivity = null },
            confirmLabel = stringResource(R.string.clear_activity_confirm),
            confirm = { onEvent(action) },
        )
    }
    pendingFolderUri?.let { uri ->
        val folders = state.selectedFolders
        val folder = folders.firstOrNull { it.uri == uri } ?: return@let
        val context = LocalContext.current
        val parents = folders.filter { it.covers(folder) }
        val message = when {
            state.usesSharedStorage -> stringResource(R.string.folder_remove_shared, folder.label(context))
            parents.isNotEmpty() -> stringResource(R.string.folder_remove_parent, folder.label(context), parents.joinToString("\n") { it.label(context) })
            !folder.readable -> folder.label(context)
            else -> stringResource(R.string.remove_folder_access_confirm_message, folder.label(context))
        }
        InfoDialog(
            title = stringResource(if (folder.readable) R.string.remove_folder_access else R.string.folder_remove_missing_title),
            text = message,
            dismiss = { pendingFolderUri = null },
            confirmLabel = stringResource(if (folder.readable) R.string.remove_folder_access_confirm else R.string.folder_remove_missing),
            confirm = {
                onEvent(SettingsEvent.FolderRemoved(uri = uri))
            },
        )
    }
}

@Composable
internal fun SettingsListPage(
    @StringRes title: Int,
    onBack: () -> Unit,
    @StringRes help: Int? = null,
    targetKey: String? = null,
    entries: List<SettingsListScope.Item>,
) {
    val titleText = stringResource(title)
    val targetIndex = if (targetKey == null) -1 else entries.indexOfFirst { block -> block.targets.any { it.id == targetKey } }
    val listState = rememberLazyListState()
    val active = LocalScreenActive.current
    val bottomPadding = screenBottomPadding()
    val navigationInset = with(LocalDensity.current) { (bottomPadding - AppDimensions.BottomSpacing).toPx() }
    val reorderViewport = remember(listState, navigationInset) { ReorderViewport(listState, navigationInset) }
    val hasReorderableBlock = entries.any { it.reorderable }
    var positioned by rememberSaveable(targetKey) { mutableStateOf(false) }
    val highlight = rememberSettingsHighlight(targetKey = targetKey.takeIf { targetIndex >= 0 }, active = active && positioned)
    val arrival = remember(targetKey, highlight) { targetKey?.let { SettingsArrival(it, highlight) } }
    LaunchedEffect(active, arrival, targetIndex, navigationInset) {
        if (!active || positioned || arrival == null || targetIndex < 0) return@LaunchedEffect
        val layout = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        if (layout.visibleItemsInfo.none { it.index == targetIndex }) {
            val offset = if (targetIndex > layout.visibleItemsInfo.last().index) 1 - layout.viewportEndOffset else 0
            listState.scrollToItem(targetIndex, scrollOffset = offset)
        }
        val size = snapshotFlow { arrival.targetSize }.filterNotNull().first()
        arrival.requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + navigationInset))
        positioned = true
    }
    SettingsPageLayout(
        title = titleText,
        actions = { help?.let { SettingsHelpButton(title = titleText, text = stringResource(it)) } },
        onBack = onBack,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().then(
                if (hasReorderableBlock) Modifier.onGloballyPositioned { reorderViewport.coordinates = it } else Modifier,
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
            contentPadding = PaddingValues(
                start = AppDimensions.SettingsSideInset,
                end = AppDimensions.SettingsSideInset,
                top = AppDimensions.SettingsHeaderGap,
                bottom = bottomPadding,
            ),
        ) {
            items(entries, key = { it.key }, contentType = { it.contentType }) { entry ->
                val entryArrival = arrival?.takeIf { target -> entry.targets.any { it.id == target.id } }
                CompositionLocalProvider(LocalSettingsArrival provides entryArrival) {
                    if (entry.reorderable) {
                        CompositionLocalProvider(LocalReorderViewport provides reorderViewport) {
                            entry.content()
                        }
                    } else {
                        entry.content()
                    }
                }
            }
        }
    }
}
