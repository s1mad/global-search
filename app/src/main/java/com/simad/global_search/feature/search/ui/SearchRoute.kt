package com.simad.global_search.feature.search.ui

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.search.execution.ContactMenuChoices
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.feature.search.model.selection
import com.simad.global_search.feature.search.presentation.SearchEvent
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.presentation.SearchViewModel
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.input.SearchInputActions
import com.simad.global_search.feature.search.ui.menus.ContactResultMenu
import com.simad.global_search.feature.search.ui.state.rememberSearchScreenState
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.platform.browsersFor
import com.simad.global_search.platform.openAppInfo
import com.simad.global_search.platform.requestAppShortcut
import com.simad.global_search.ui.navigation.LocalScreenActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ContactMenuSelection(
    val result: SearchResult,
    val choices: ContactMenuChoices,
)

@Composable
internal fun SearchRoute(
    launch: SearchLaunchRequest,
    active: Boolean,
    interactionsBlocked: Boolean,
    canInteract: () -> Boolean,
    onAccessRequest: (SearchAccessRequest) -> Unit,
    onNavigateToSettings: (String?) -> Unit,
    onEditAliases: (AppEntry) -> Unit,
) {
    val viewModel = hiltViewModel<SearchViewModel, SearchViewModel.Factory>(
        creationCallback = { it.create(initialQuery = launch.query, launchId = launch.id) },
    )
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val screenActive = active && LocalScreenActive.current
    if (active) {
        ReportDrawnWhen { state.appsReadyForInitialDisplay }
    }
    val initialSelection = remember(launch.id) {
        val length = state.input.text.length
        TextRange(start = if (viewModel.isNewLaunch && launch.selectQuery) 0 else length, end = length)
    }
    val screenState = rememberSearchScreenState(
        initialSelection = initialSelection,
        query = state.input.text,
        source = state.sourceFilter,
    )
    val context = LocalContext.current
    val executor = remember(context) { SearchResultExecutor(context) }
    val scope = rememberCoroutineScope()
    var contactMenu by remember { mutableStateOf<ContactMenuSelection?>(null) }
    var contactMenuExpanded by remember(screenActive, state.input.text, state.sourceFilter, state.device.permissions.contacts, state.preferences.contactActions) {
        mutableStateOf(false)
    }

    fun activate(
        selection: SearchResultSelection,
        query: String? = null,
    ) {
        if (!canInteract()) return
        val result = selection.result
        val action = viewModel.actionForSelection(selection) ?: return
        contactMenuExpanded = false
        when (val outcome = executor.execute(result, action)) {
            ExecutionResult.Ignored -> {
                Unit
            }

            is ExecutionResult.Opened -> {
                viewModel.onEvent(
                    SearchEvent.ResultOpened(
                        result = result.copy(action = action),
                        message = outcome.message,
                        query = query,
                    ),
                )
            }

            is ExecutionResult.ChooseContact -> {
                contactMenu = ContactMenuSelection(result, outcome.choices)
                contactMenuExpanded = true
            }

            is ExecutionResult.OpenSettings -> {
                onNavigateToSettings(outcome.setting)
            }

            is ExecutionResult.NeedsAccess -> {
                onAccessRequest(SearchAccessRequest(outcome.source, AccessPurpose.RecoverResult))
            }

            is ExecutionResult.Failed -> {
                viewModel.onEvent(SearchEvent.MessageShown(outcome.message))
            }
        }
    }

    SearchScreen(
        uiState = state,
        inputActions = SearchInputActions(
            editQuery = { text, lineBreak -> if (canInteract()) viewModel.editQuery(text, lineBreak) else null },
            toggleNumericKeyboard = viewModel::toggleNumericKeyboard,
            addDraft = viewModel::addDraft,
            focusDraft = viewModel::focusDraft,
            editDraft = viewModel::editDraft,
            removeDraft = viewModel::removeDraft,
            copyDraft = { id, expression, resultId ->
                viewModel.draftAnswer(id, expression, resultId)?.let { activate(it.selection(), expression) }
            },
        ),
        onExpandSection = viewModel::expandSection,
        onCollapseSection = viewModel::collapseSection,
        screenState = screenState,
        active = screenActive && !interactionsBlocked,
        onSubmitResult = { result ->
            viewModel.resultForKeyboardSelection(displayedState = state, result = result)?.let { activate(it.selection()) }
        },
        onOpenSettings = { onNavigateToSettings(null) },
        onConfigureAccess = { onAccessRequest(SearchAccessRequest(it, AccessPurpose.Search)) },
        resultActions = SearchResultActions(
            execute = { activate(it) },
            convert = { result, action ->
                viewModel
                    .takeIf { canInteract() }
                    ?.resultForKeyboardSelection(state, result)
                    ?.takeIf { it.conversion == result.conversion }
                    ?.let { viewModel.changeConversion(it, action) }
            },
            browsers = { url -> browsersFor(context, url.toUri()) },
            appInfo = {
                if (!context.openAppInfo(it.packageName)) {
                    viewModel.onEvent(SearchEvent.MessageShown(SearchMessage.LAUNCH_FAILED))
                }
            },
            shortcut = { component, title ->
                scope.launch {
                    if (!withContext(Dispatchers.IO) {
                            requestAppShortcut(
                                context = context,
                                component = component,
                                title = title,
                            )
                        }
                    ) {
                        viewModel.onEvent(
                            SearchEvent.MessageShown(SearchMessage.SHORTCUT_UNAVAILABLE),
                        )
                    }
                }
            },
            aliases = onEditAliases,
        ),
    )
    contactMenu?.let { (result, choices) ->
        ContactResultMenu(
            choices = choices,
            title = result.title,
            expanded = contactMenuExpanded,
            onDismiss = { contactMenuExpanded = false },
            onSelect = { choice -> activate(result.selection(choice)) },
        )
    }
}
