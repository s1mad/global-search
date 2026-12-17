package com.simad.global_search.feature.settings.ui.services

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.editorFooterModifier
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.components.screenBottomPadding

@Composable
internal fun ServiceDetails(
    id: String,
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
) {
    val active = state.activeServices.find { it.service.id == id }
    val previous = state.previousServices.find { it.service.id == id }
    val preset = if (active == null && previous == null) state.serviceCatalog.find { it.service.id == id } else null
    val presentation = active?.presentation ?: previous?.presentation ?: preset?.presentation
    val service = active?.service ?: previous?.service ?: preset?.service
    val title = if (service != null && presentation != null) {
        SettingsCatalog.serviceItem(service, presentation::titleFor).title.resolve(LocalContext.current)
    } else {
        stringResource(R.string.search_service_editor)
    }
    val icon = presentation?.icon
    val primary = when {
        active != null -> R.string.remove_search_service
        previous != null -> R.string.restore_search_service
        preset != null -> R.string.add_service_preset
        else -> null
    }
    var confirmation by rememberSaveable(id) { mutableStateOf(false) }

    fun apply(event: SettingsEvent.PreferenceChange) {
        onEvent(event)
        onBack()
    }
    SettingsPageLayout(title = title, onBack = onBack) {
        Spacer(modifier = Modifier.weight(1f))
        if (icon != null) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SearchServiceBadge(icon = icon)
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        if (primary != null) {
            SettingsActions(
                primary = stringResource(primary),
                primaryEnabled = previous?.canRestore ?: true,
                secondary = if (previous?.canForget == true) stringResource(R.string.forget_search_service) else null,
                onPrimary = {
                    when {
                        active != null -> confirmation = true
                        previous?.canRestore == true -> apply(SettingsEvent.RestoreService(id))
                        preset != null -> apply(SettingsEvent.AddServicePreset(id))
                    }
                },
                onSecondary = { confirmation = true },
                modifier = editorFooterModifier.padding(bottom = screenBottomPadding()),
            )
        }
    }
    if (confirmation && (active != null || previous?.canForget == true)) {
        val remove = active != null
        val label = stringResource(if (remove) R.string.remove_search_service else R.string.forget_search_service)
        InfoDialog(
            title = label,
            text = stringResource(if (remove) R.string.remove_search_service_message else R.string.forget_search_service_message, title),
            dismiss = { confirmation = false },
            confirmLabel = label,
            confirm = {
                confirmation = false
                apply(if (remove) SettingsEvent.RemoveService(id) else SettingsEvent.ForgetService(id))
            },
        )
    }
}
