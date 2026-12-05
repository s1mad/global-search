package com.simad.global_search.feature.settings.ui.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.navigation.ServiceEditorDestination
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import java.util.UUID

internal data class ServiceAppSelection(
    val componentId: String,
    val label: String,
) {
    companion object {
        val Saver = Saver<ServiceAppSelection?, List<String>>(
            save = { selection ->
                selection?.let { listOf(it.componentId, it.label) } ?: emptyList()
            },
            restore = { saved ->
                if (saved.size == 2) ServiceAppSelection(componentId = saved[0], label = saved[1]) else null
            },
        )
    }
}

@Stable
internal class ServiceEditorDraft(
    val original: SearchService?,
    val target: SearchServiceDestination,
    val initialName: String,
    private val id: String,
    private val installedApp: ServiceAppSelection?,
    nameState: MutableState<TextFieldValue>,
    urlState: MutableState<TextFieldValue>,
    chosenAppState: MutableState<ServiceAppSelection?>,
    confirmDeleteState: MutableState<Boolean>,
) {
    var name by nameState
    var url by urlState
    var chosenApp by chosenAppState
    var confirmDelete by confirmDeleteState

    val appName: String
        get() = (chosenApp ?: installedApp)?.label.orEmpty()

    val appComponent: String?
        get() = chosenApp?.componentId ?: (target as? SearchServiceDestination.App)?.componentId

    fun toService(): SearchService {
        val initial = original ?: SearchService(id = id, title = "", destination = target, enabled = true)
        val enteredName = name.text.trim().ifEmpty { if (target is SearchServiceDestination.App) appName else "" }
        val renamed = enteredName != initialName
        return initial.copy(
            title = if (renamed) enteredName else initial.title,
            destination = when (target) {
                is SearchServiceDestination.Url -> target.copy(template = url.text.trim())
                is SearchServiceDestination.App -> target.copy(componentId = appComponent)
                SearchServiceDestination.ChatGpt -> target
            },
            localizedTitles = if (renamed) emptyMap() else initial.localizedTitles,
        )
    }
}

@Composable
internal fun rememberServiceEditorEntry(
    destination: ServiceEditorDestination,
    state: SettingsUiState,
): ServiceEditorDraft? = key(destination) {
    when (destination) {
        is SettingsDestination.EditService -> {
            val service = remember { state.preferences.searchServices.find { it.id == destination.id } }
            service?.let { rememberServiceEditorDraft(original = it, target = it.destination, installedApps = state.device.apps) }
        }

        is SettingsDestination.NewService -> {
            rememberServiceEditorDraft(
                original = null,
                target = destination.kind.destination,
                installedApps = state.device.apps,
            )
        }
    }
}

@Composable
private fun rememberServiceEditorDraft(
    original: SearchService?,
    target: SearchServiceDestination,
    installedApps: List<AppEntry>,
): ServiceEditorDraft {
    val language = LocalConfiguration.current.locales[0].language
    val initialName = rememberSaveable { original?.titleFor(language).orEmpty() }
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    val name = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initialName)) }
    val url = rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue((target as? SearchServiceDestination.Url)?.template.orEmpty()))
    }
    val chosenApp = rememberSaveable(stateSaver = ServiceAppSelection.Saver) {
        mutableStateOf<ServiceAppSelection?>(null)
    }
    val confirmDelete = rememberSaveable { mutableStateOf(false) }
    val componentId = (target as? SearchServiceDestination.App)?.componentId
    val installedApp = remember(componentId, installedApps) {
        componentId?.let { id ->
            installedApps.find { it.component.flattenToString() == id }?.let {
                ServiceAppSelection(componentId = id, label = it.label)
            }
        }
    }
    return remember(original, target, installedApp) {
        ServiceEditorDraft(
            original = original,
            target = target,
            initialName = initialName,
            id = id,
            installedApp = installedApp,
            nameState = name,
            urlState = url,
            chosenAppState = chosenApp,
            confirmDeleteState = confirmDelete,
        )
    }
}
