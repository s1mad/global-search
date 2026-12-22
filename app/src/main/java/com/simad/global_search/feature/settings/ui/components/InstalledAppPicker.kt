package com.simad.global_search.feature.settings.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppTileIcon
import com.simad.global_search.ui.components.SearchStyledTextField
import com.simad.global_search.ui.components.TileSearchElement
import com.simad.global_search.ui.components.appArrival
import com.simad.global_search.ui.components.appTileMotion
import com.simad.global_search.ui.components.bottomHalfBackground
import com.simad.global_search.ui.components.extendBottomViewport
import com.simad.global_search.ui.components.handedGridRow
import com.simad.global_search.ui.components.rankStartsAtLayoutStart
import com.simad.global_search.ui.components.rememberAppGridMotion
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun InstalledAppPicker(
    @StringRes title: Int,
    state: SettingsUiState,
    onAppSelected: (AppEntry) -> Unit,
    onBack: () -> Unit,
    excludedApps: Set<String> = emptySet(),
) {
    val gridState = rememberLazyGridState()
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var fieldHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val overlap = with(density) { fieldHeight.toDp() }
    val gridBottomGap = AppDimensions.BottomSpacing / density.fontScale.coerceIn(1f, 2f)
    val focusRequester = remember { FocusRequester() }
    val filter = query.text.trim()
    val apps = remember(state.device.apps, state.preferences.aliases, filter, excludedApps) {
        state.device.apps.filter { app ->
            val packageName = app.component.packageName
            (excludedApps.isEmpty() || app.component.flattenToString() !in excludedApps) &&
                (
                    app.label.contains(filter, ignoreCase = true) ||
                        packageName.contains(filter, ignoreCase = true) ||
                        state.preferences.aliases[packageName]
                            .orEmpty()
                            .any { it.contains(filter, ignoreCase = true) }
                )
        }
    }
    val motion = rememberAppGridMotion(
        appIds = remember(apps) { apps.map { it.component.flattenToString() } },
        gridState = gridState,
    )

    fun updateQuery(edit: TextFieldValue) {
        if (edit.text.trim() != filter &&
            (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)
        ) {
            gridState.requestScrollToItem(0)
        }
        query = edit
    }

    SettingsPageLayout(
        title = stringResource(title),
        onBack = onBack,
        inputPage = true,
    ) {
        val rankStartsAtStart = rankStartsAtLayoutStart(
            leftHanded = state.preferences.leftHanded,
            direction = LocalLayoutDirection.current,
        )
        val cells = remember(apps, rankStartsAtStart) {
            apps.chunked(AppGrid.COLUMNS).flatMap { row ->
                row.handedGridRow(columns = AppGrid.COLUMNS, rankStartsAtStart = rankStartsAtStart)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(AppGrid.COLUMNS),
            state = gridState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .extendBottomViewport(fieldHeight)
                .clipToBounds(),
            reverseLayout = true,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            contentPadding = PaddingValues(
                start = AppDimensions.SettingsSideInset,
                end = AppDimensions.SettingsSideInset,
                top = AppDimensions.SettingsHeaderGap,
                bottom = overlap + gridBottomGap,
            ),
        ) {
            items(
                count = cells.size,
                key = { index -> cells[index]?.let { motion.getValue(it.component.flattenToString()).key } ?: "picker_empty_$index" },
                contentType = { index -> if (cells[index] == null) "empty" else "app" },
            ) { index ->
                val app = cells[index]
                if (app == null) {
                    Spacer(modifier = Modifier.height(0.dp))
                } else {
                    Box(
                        modifier = Modifier.appTileMotion(this).appArrival(
                            replacing = motion.getValue(app.component.flattenToString()).replacesVisibleApp,
                        ),
                    ) {
                        TileSearchElement(
                            title = app.label,
                            icon = { size -> AppTileIcon(component = app.component, size = size) },
                            onClick = { onAppSelected(app) },
                        )
                    }
                }
            }
            if (apps.isEmpty() && (filter.isNotBlank() || excludedApps.isNotEmpty())) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AnimatedText(
                        text = stringResource(R.string.alias_no_apps_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { fieldHeight = it.height }
                .bottomHalfBackground(MaterialTheme.colorScheme.background),
        ) {
            SearchStyledTextField(
                value = query,
                onValueChange = ::updateQuery,
                focusRequester = focusRequester,
                onFocused = {},
                placeholder = stringResource(R.string.find_an_app),
                closeDescription = stringResource(R.string.clear_query),
                onClose = if (query.text.isNotEmpty()) {
                    { updateQuery(TextFieldValue()) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.padding(horizontal = AppDimensions.SettingsSideInset),
                singleLine = true,
                maxLines = 1,
            )
        }
    }
}
