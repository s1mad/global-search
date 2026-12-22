package com.simad.global_search.feature.settings.ui.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.WebTemplates
import com.simad.global_search.feature.settings.navigation.ServiceEditorDestination
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import java.util.UUID

@Stable
internal class ServiceEditorDraft(
    val original: SearchService?,
    val target: SearchServiceDestination,
    val initialName: String,
    private val id: String,
    nameState: MutableState<TextFieldValue>,
    urlState: MutableState<TextFieldValue>,
    chosenAppState: MutableState<String?>,
    confirmDeleteState: MutableState<Boolean>,
) {
    var name by nameState
    var url by urlState
    var chosenAppComponent by chosenAppState
    var confirmDelete by confirmDeleteState

    val opensApp: Boolean
        get() = target is SearchServiceDestination.App

    val hasNonEmptyChanges: Boolean
        get() {
            val template = (target as? SearchServiceDestination.Url)?.template.orEmpty()
            val editedName = name.text != initialName
            val editedUrl = url.text != template
            return chosenAppComponent != null ||
                ((editedName || editedUrl) && (name.text.isNotBlank() || url.text.isNotBlank()))
        }

    val urlProblem: WebTemplates.Problem?
        get() = url.text
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let(WebTemplates::problem)

    val httpsAlternative: String?
        get() = url.text
            .trim()
            .takeIf { it.startsWith("http://") && it.length < SearchService.MAX_TEMPLATE_LENGTH && urlProblem == null }
            ?.replaceFirst("http://", "https://")

    fun correctUrl() {
        val corrected = urlProblem?.correction ?: httpsAlternative ?: return
        url = TextFieldValue(corrected, TextRange(corrected.length))
    }

    val service: SearchService
        get() = (original ?: SearchService(id = id, title = "", destination = target)).edit(
            displayedTitle = initialName,
            name = name.text,
            template = url.text,
            component = chosenAppComponent ?: (target as? SearchServiceDestination.App)?.componentId,
        )
}

@Composable
internal fun rememberServiceEditorEntry(
    destination: ServiceEditorDestination,
    state: SettingsUiState,
): ServiceEditorDraft? = key(destination) {
    when (destination) {
        is SettingsDestination.EditService -> {
            val service = state.preferences.searchServices.find { it.id == destination.id && !SearchServiceCatalog.isOriginal(it) }
            service?.let { rememberServiceEditorDraft(original = it, target = it.destination) }
        }

        SettingsDestination.NewWebsiteService -> {
            rememberServiceEditorDraft(
                original = null,
                target = SearchServiceDestination.Url(template = ""),
            )
        }
    }
}

@Composable
private fun rememberServiceEditorDraft(
    original: SearchService?,
    target: SearchServiceDestination,
): ServiceEditorDraft {
    val language = LocalConfiguration.current.locales[0].language
    val initialName = rememberSaveable { original?.titleFor(language).orEmpty() }
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    val name = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initialName)) }
    val url = rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue((target as? SearchServiceDestination.Url)?.template.orEmpty()))
    }
    val chosenApp = rememberSaveable { mutableStateOf<String?>(null) }
    val confirmDelete = rememberSaveable { mutableStateOf(false) }
    return remember(original, target) {
        ServiceEditorDraft(
            original = original,
            target = target,
            initialName = initialName,
            id = id,
            nameState = name,
            urlState = url,
            chosenAppState = chosenApp,
            confirmDeleteState = confirmDelete,
        )
    }
}
