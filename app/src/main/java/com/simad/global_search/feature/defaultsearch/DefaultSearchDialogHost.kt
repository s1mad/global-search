package com.simad.global_search.feature.defaultsearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.ui.components.InfoDialog

@Composable
internal fun DefaultSearchDialogHost(
    dialog: DefaultSearchDialog,
    onDismiss: () -> Unit,
    onOpenSettings: (DefaultSearchTarget) -> Unit,
) {
    val body = stringResource(dialog.body)
    val extra = dialog.extra?.let { stringResource(it) }
    key(dialog) {
        InfoDialog(
            title = stringResource(dialog.title),
            text = listOfNotNull(body, extra).joinToString("\n\n"),
            dismiss = onDismiss,
            confirmLabel = dialog.target?.let { stringResource(R.string.default_search_open) },
            dismissLabel = stringResource(R.string.close_help),
            confirm = dialog.target?.let { { onOpenSettings(it) } },
        )
    }
}
