package com.simad.global_search.feature.settings.ui.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.WebTemplates
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsHelpButton
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.SettingsTextField
import com.simad.global_search.feature.settings.ui.components.editorFooterModifier
import com.simad.global_search.presentation.ServicePresentation
import com.simad.global_search.ui.components.AdviceAction
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun ServiceEditor(
    draft: ServiceEditorDraft,
    selectedApp: ServicePresentation?,
    originalApp: ServicePresentation?,
    onChooseApp: () -> Unit,
    onBack: () -> Unit,
    onSave: (SearchService) -> Unit,
    onRemove: () -> Unit,
) {
    val service = draft.original
    val target = draft.target
    val opensApp = draft.opensApp
    val language = LocalConfiguration.current.locales[0].language
    val result = draft.service
    val title = stringResource(
        when {
            opensApp -> R.string.copy_and_open_app
            service != null -> R.string.search_service_editor
            else -> R.string.add_search_service
        },
    )
    val help = when (target) {
        is SearchServiceDestination.App -> R.string.copy_and_open_app_help
        SearchServiceDestination.Assistant.CHATGPT -> R.string.chatgpt_service_help
        SearchServiceDestination.Assistant.CLAUDE -> R.string.claude_service_help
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
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = AppDimensions.SettingsSideInset)
                .verticalScroll(rememberScrollState(), reverseScrolling = true),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsGroupGap, Alignment.Bottom),
        ) {
            val problem = if (target is SearchServiceDestination.Url) draft.urlProblem else null
            val message = when (problem?.error) {
                WebTemplates.Error.LENGTH -> stringResource(R.string.search_service_url_length, SearchService.MAX_TEMPLATE_LENGTH)
                WebTemplates.Error.SCHEME -> stringResource(R.string.search_service_url_scheme)
                WebTemplates.Error.HOST -> stringResource(R.string.search_service_url_host)
                WebTemplates.Error.CREDENTIALS -> stringResource(R.string.search_service_url_credentials)
                WebTemplates.Error.QUERY -> stringResource(R.string.search_service_url_query)
                WebTemplates.Error.SYNTAX -> stringResource(R.string.search_service_url_syntax)
                WebTemplates.Error.SPACES -> stringResource(R.string.search_service_url_spaces)
                null -> null
            }
            if (target is SearchServiceDestination.Url) {
                val offerHttps = draft.httpsAlternative != null
                val action = when {
                    problem?.correction != null -> R.string.search_service_url_encode_spaces
                    offerHttps -> R.string.search_service_url_use_https
                    else -> null
                }
                AdviceCard(
                    text = message ?: stringResource(if (offerHttps) R.string.search_service_url_http else R.string.search_service_url_hint),
                    primary = action?.let { AdviceAction(stringResource(it), draft::correctUrl) },
                )
            }
            if (opensApp) {
                SettingsElement(
                    title = stringResource(R.string.choose_search_app),
                    subtitle = selectedApp?.titleFor(language),
                    leading = selectedApp?.let { { SearchServiceBadge(icon = it.icon) } },
                    action = SettingsElementAction.Chevron(onClick = onChooseApp),
                )
            } else {
                SettingsTextField(
                    value = draft.name,
                    onValueChange = { draft.name = it.copy(text = it.text.take(SearchService.MAX_TITLE_LENGTH)) },
                    placeholder = stringResource(R.string.search_service_name),
                    clearDescription = stringResource(R.string.clear_search_service_name),
                    keyboardOptions = KeyboardOptions.Default,
                )
            }
            if (target is SearchServiceDestination.Url) {
                SettingsTextField(
                    value = draft.url,
                    errorMessage = message,
                    onValueChange = { draft.url = it },
                    placeholder = stringResource(R.string.search_service_url),
                    clearDescription = stringResource(R.string.clear_search_service_url),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        }
        SettingsActions(
            secondary = if (service != null) stringResource(R.string.remove_search_service) else null,
            primary = stringResource(R.string.save_search_service),
            primaryEnabled = result.valid,
            onSecondary = { draft.confirmDelete = true },
            onPrimary = { onSave(result) },
            modifier = editorFooterModifier,
            minHeight = AppDimensions.ServiceEditorActionHeight,
        )
    }
    if (draft.confirmDelete && service != null) {
        InfoDialog(
            title = stringResource(R.string.remove_search_service),
            text = stringResource(R.string.remove_search_service_message, originalApp?.titleFor(language) ?: draft.initialName),
            dismiss = { draft.confirmDelete = false },
            confirmLabel = stringResource(R.string.remove_search_service),
            confirm = onRemove,
        )
    }
}
