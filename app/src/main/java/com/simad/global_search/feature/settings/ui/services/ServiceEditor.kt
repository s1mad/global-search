package com.simad.global_search.feature.settings.ui.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.feature.settings.ui.components.EditorPrimaryAction
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsHelpButton
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.SettingsTextField
import com.simad.global_search.feature.settings.ui.components.editorFooterModifier
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun ServiceEditor(
    draft: ServiceEditorDraft,
    onChooseApp: () -> Unit,
    onBack: () -> Unit,
    onSave: (SearchService) -> Unit,
    onRemove: () -> Unit,
) {
    val service = draft.original
    val target = draft.target
    val opensApp = target is SearchServiceDestination.App
    val appName = draft.appName
    val result = draft.toService()
    val title = stringResource(
        when {
            opensApp -> R.string.copy_and_open_app
            service != null -> R.string.search_service_editor
            else -> R.string.add_search_service
        },
    )
    val help = when (target) {
        is SearchServiceDestination.App -> R.string.copy_and_open_app_help
        SearchServiceDestination.ChatGpt -> R.string.chatgpt_service_help
        else -> R.string.search_service_editor_help
    }
    SettingsPageLayout(
        title = title,
        onBack = onBack,
        inputPage = true,
        actions = {
            SettingsHelpButton(title = title, text = stringResource(help))
        },
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimensions.SettingsSideInset)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsGroupGap),
        ) {
            if (opensApp) {
                SettingsElement(
                    title = stringResource(R.string.choose_search_app),
                    subtitle = appName.ifEmpty { draft.appComponent?.substringBefore('/') },
                    action = SettingsElementAction.Chevron(onClick = onChooseApp),
                )
            }
            SettingsTextField(
                value = draft.name,
                onValueChange = { draft.name = it.copy(text = it.text.take(80)) },
                placeholder = appName.takeIf { opensApp && it.isNotBlank() } ?: stringResource(R.string.search_service_name),
                keyboardOptions = KeyboardOptions.Default,
            )
            if (target is SearchServiceDestination.Url) {
                SettingsTextField(
                    value = draft.url,
                    onValueChange = { draft.url = it.copy(text = it.text.take(2048)) },
                    placeholder = stringResource(R.string.search_service_url),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        }
        val save = stringResource(R.string.save_search_service)
        if (service == null) {
            EditorPrimaryAction(
                label = save,
                onClick = { onSave(result) },
                enabled = result.valid,
                minHeight = if (opensApp) AppDimensions.AppEditorActionHeight else AppDimensions.ServiceEditorActionHeight,
            )
        } else {
            SettingsActions(
                secondary = stringResource(R.string.remove_search_service),
                primary = save,
                primaryEnabled = result.valid,
                onSecondary = { draft.confirmDelete = true },
                onPrimary = { onSave(result) },
                modifier = editorFooterModifier,
                minHeight = AppDimensions.ServiceEditorActionHeight,
            )
        }
    }
    if (draft.confirmDelete && service != null) {
        InfoDialog(
            title = stringResource(R.string.remove_search_service),
            text = stringResource(R.string.remove_search_service_message, draft.initialName),
            dismiss = { draft.confirmDelete = false },
            confirmLabel = stringResource(R.string.remove_search_service),
            confirm = onRemove,
        )
    }
}
