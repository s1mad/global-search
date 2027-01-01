package com.simad.global_search.feature.search.ui

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.search.execution.ContactMenuChoices
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.model.SearchReset
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.feature.search.presentation.SearchEvent
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.presentation.SearchViewModel
import com.simad.global_search.feature.search.presentation.contactNumbers
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.input.LocalInitialSearchKeyboard
import com.simad.global_search.feature.search.ui.input.SearchInputActions
import com.simad.global_search.feature.search.ui.menus.ContactResultMenu
import com.simad.global_search.feature.search.ui.state.SearchResultFrame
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
    onAccessRequest: (SearchAccessRequest) -> Unit,
    onSearchResetAvailable: (SearchReset?) -> Unit,
    onNavigateToSettings: (String?) -> Unit,
    onEditAliases: (AppEntry) -> Unit,
) {
    val viewModel = hiltViewModel<SearchViewModel, SearchViewModel.Factory>(
        creationCallback = { it.create(initialQuery = launch.query, launchId = launch.id) },
    )
    val latest = viewModel.uiState.collectAsStateWithLifecycle()
    val screenActive = active && LocalScreenActive.current
    val keyboard = LocalInitialSearchKeyboard.current
    val resultFrame = remember(viewModel, active) { SearchResultFrame(viewModel.uiState.value) }
    val state = remember(resultFrame, latest, keyboard) {
        derivedStateOf(structuralEqualityPolicy()) {
            resultFrame.stateForDisplay(latest.value, restoringKeyboard = (keyboard?.reservedHeight ?: 0) > 0)
        }
    }.value
    SideEffect { resultFrame.displayed(state) }
    if (active) {
        ReportDrawnWhen { state.appsReadyForInitialDisplay }
        if (keyboard != null && state.appsReadyForInitialDisplay) {
            SideEffect { keyboard.onResultsReady() }
        }
    }
    val initialSelection = remember(launch.id) {
        val length = viewModel.editorInput.value.text.length
        TextRange(start = if (viewModel.isNewLaunch && launch.selectQuery) 0 else length, end = length)
    }
    val screenState = rememberSearchScreenState(
        initialSelection = initialSelection,
        query = state.input.text,
        source = state.results.sourceFilter,
        editorQuery = { viewModel.editorInput.value.text },
    )
    val atStart by remember(screenState) {
        derivedStateOf { !screenState.viewport.grid.canScrollBackward && screenState.viewport.selectedId == null }
    }
    val editorModifier = remember(resultFrame, screenState.queryField) {
        Modifier.drawWithContent {
            drawContent()
            resultFrame.editorDrawn(viewModel.uiState.value.inputRevision) { screenState.queryField.text }
        }
    }
    val context = LocalContext.current
    val executor = remember(context) { SearchResultExecutor(context) }
    val scope = rememberCoroutineScope()
    var contactMenu by remember { mutableStateOf<ContactMenuSelection?>(null) }
    var contactMenuExpanded by remember(screenActive, state.input.text, state.results.sourceFilter, state.device.permissions.contacts, state.preferences.contactActions) {
        mutableStateOf(false)
    }

    fun activate(
        selection: SearchResultSelection,
        query: String? = null,
    ) {
        val action = viewModel.actionForSelection(selection) ?: return
        contactMenuExpanded = false
        when (val outcome = executor.execute(selection.result, action)) {
            ExecutionResult.Ignored -> {}

            is ExecutionResult.Opened -> {
                viewModel.onEvent(
                    SearchEvent.ResultOpened(
                        result = selection.result.copy(action = action),
                        message = outcome.message,
                        query = query,
                    ),
                )
            }

            is ExecutionResult.ChooseContact -> {
                contactMenu = ContactMenuSelection(selection.result, outcome.choices)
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

    val canReset = active && atStart && !contactMenuExpanded && state.results.sourceFilter == null &&
        state.expansion == null && !state.calculation.workspaceVisible && !state.calculation.numericKeyboard
    SearchScreen(
        uiState = state,
        onMessageDismissed = viewModel::dismissMessage,
        editorInput = viewModel.editorInput,
        editorModifier = editorModifier,
        onReplaceAvailable = { replace ->
            val pristine = state.inputRevision == 0L && screenState.queryField.text.isEmpty()
            onSearchResetAvailable(if (canReset) SearchReset(pristine, replace) else null)
        },
        inputActions = SearchInputActions(
            editQuery = { text ->
                val previous = viewModel.editorInput.value.text
                viewModel.editQuery(text).also { edit ->
                    if (screenActive && edit.text != previous) resultFrame.edited(edit.text, viewModel.pendingInputRevision)
                }
            },
            editCalculationQuery = { text ->
                resultFrame.edited(text, revision = null)
                viewModel.editCalculationQuery(text)
            },
            replaceQuery = { text ->
                resultFrame.edited(text, revision = null)
                viewModel.replaceQuery(text)
            },
            keyboardAction = { viewModel.uiState.value.calculation.keyboardAction },
            toggleNumericKeyboard = viewModel::toggleNumericKeyboard,
            addDraft = viewModel::addDraft,
            focusDraft = viewModel::focusDraft,
            editDraft = viewModel::editDraft,
            removeDraft = viewModel::removeDraft,
            copyDraft = { id, expression, resultId ->
                viewModel.draftAnswer(id, expression, resultId)?.let { activate(SearchResultSelection(it), expression) }
            },
        ),
        onExpandSection = viewModel::expandSection,
        onCollapseSection = viewModel::collapseSection,
        columnActions = ColumnSuggestionActions(
            open = { source -> onNavigateToSettings(ResultColumns.settingBySource.getValue(source).id) },
            dismiss = viewModel::dismissColumnSuggestion,
        ),
        screenState = screenState,
        active = screenActive,
        onSubmitResult = { result ->
            viewModel.resultForKeyboardSelection(displayedState = state, result = result)?.let { activate(SearchResultSelection(it)) }
        },
        onOpenSettings = { onNavigateToSettings(null) },
        onConfigureAccess = { source ->
            val purpose = if (source == SearchSource.CALENDAR && state.input.text.isBlank()) {
                AccessPurpose.HomeCalendarWidget
            } else {
                AccessPurpose.Search
            }
            onAccessRequest(SearchAccessRequest(source, purpose))
        },
        resultActions = SearchResultActions(
            execute = ::activate,
            convert = { result, action ->
                viewModel
                    .resultForKeyboardSelection(state, result)
                    ?.takeIf { it.conversion == result.conversion }
                    ?.let { viewModel.changeConversion(it, action) }
            },
            resolveBrowsers = { url -> browsersFor(context, url.toUri()) },
            showMessage = { viewModel.onEvent(SearchEvent.MessageShown(it)) },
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
    contactMenu?.let { menu ->
        ContactResultMenu(
            choices = menu.choices,
            numbersToCopy = menu.result.contactNumbers(),
            title = menu.result.title,
            expanded = contactMenuExpanded,
            onDismiss = { contactMenuExpanded = false },
            onSelect = { choice -> activate(SearchResultSelection(menu.result, choice)) },
        )
    }
}
