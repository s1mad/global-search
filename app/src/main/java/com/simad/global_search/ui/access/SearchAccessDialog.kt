package com.simad.global_search.ui.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.R
import com.simad.global_search.platform.access.AccessAction
import com.simad.global_search.platform.access.AccessDialogData
import com.simad.global_search.platform.access.SearchAccessCoordinator
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.InfoDialogAction

@Composable
internal fun SearchAccessDialogHost(coordinator: SearchAccessCoordinator) {
    val flow by coordinator.operations.collectAsStateWithLifecycle()
    val decisions by coordinator.decisions.collectAsStateWithLifecycle()
    val current = flow ?: return
    val data = coordinator.dialogData(current, decisions) ?: return
    SearchAccessDialog(
        id = current.id,
        data = data,
        onAccept = { coordinator.accept(current, it) },
        onActionFinished = { coordinator.actionFinished(current, it) },
        onDismiss = { coordinator.dismiss(current) },
    )
}

@Composable
internal fun SearchAccessDialog(
    id: String,
    data: AccessDialogData,
    onAccept: (AccessAction) -> Unit,
    onActionFinished: (AccessAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val sourceLabel = stringResource(data.source.title)
    val message = stringResource(data.text)
    val settingsHint = if (data.settingsHint) stringResource(R.string.search_access_permission_settings, data.permissionGroup ?: sourceLabel) else null
    val hideHint = if (data.hideHint) stringResource(R.string.search_access_hide_hint) else null
    val body = when {
        settingsHint != null && hideHint != null -> stringResource(R.string.search_access_body_with_two_hints, message, settingsHint, hideHint)
        settingsHint != null -> stringResource(R.string.search_access_body_with_hint, message, settingsHint)
        hideHint != null -> stringResource(R.string.search_access_body_with_hint, message, hideHint)
        else -> message
    }
    val actions = data.actions.map { action ->
        val label = stringResource(action.label)
        if (action.action == AccessAction.Close) {
            InfoDialogAction(label) {}
        } else {
            InfoDialogAction(
                label,
                action.primary,
                onAccepted = { onAccept(action.action) },
                onClick = { onActionFinished(action.action) },
            )
        }
    }
    key(id) {
        InfoDialog(
            title = stringResource(R.string.search_access_title, sourceLabel),
            text = body,
            dismiss = { onDismiss() },
            actions = actions,
            overKeyboard = true,
            onDismissAccepted = { onAccept(AccessAction.Close) },
        )
    }
}
