package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.ui.components.InfoDialog

@Composable
internal fun SettingsSourceOrder(
    order: List<SearchSource>,
    targets: Map<SearchSource, SettingsItem>,
    checked: (SearchSource) -> Boolean,
    onToggle: (SearchSource, Boolean) -> Unit,
    onReorder: (List<SearchSource>) -> Unit,
    onMove: (SearchSource, Int) -> Unit,
) {
    ReorderRows(
        ids = order,
        reorder = onReorder,
    ) {
        source,
        shape,
        handle,
        ->
        val moveFarther = stringResource(R.string.move_farther_from_input)
        val moveCloser = stringResource(R.string.move_closer_to_input)
        val item = targets.getValue(source)
        SettingsElement(
            title = item.title.resolve(LocalContext.current),
            leading = handle,
            shape = shape,
            highlight = settingsTargetHighlight(item.id),
            action = SettingsElementAction.Switch(
                checked = checked(source),
                onCheckedChange = { onToggle(source, it) },
            ),
            modifier = Modifier.settingsTarget(item.id).fillMaxWidth().semantics {
                customActions = listOf(
                    CustomAccessibilityAction(moveFarther) {
                        onMove(source, 1)
                        true
                    },
                    CustomAccessibilityAction(moveCloser) {
                        onMove(source, -1)
                        true
                    },
                )
            },
        )
    }
}

@Composable
internal fun rememberCommandsHelp(): () -> Unit {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        InfoDialog(
            title = stringResource(R.string.commands_help_title),
            text = stringResource(R.string.commands_help),
            dismiss = { showHelp = false },
        )
    }
    return { showHelp = true }
}
