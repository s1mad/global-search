package com.simad.global_search.feature.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.CopiedResult
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchKeyboardAction
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.presentation.SearchTextEdit
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.answerDisplay
import com.simad.global_search.feature.search.ui.animations.rememberSearchSectionMotion
import com.simad.global_search.feature.search.ui.animations.searchPlacementLayout
import com.simad.global_search.feature.search.ui.elements.CalculationDraftSearchElement
import com.simad.global_search.feature.search.ui.elements.DraftAnswer
import com.simad.global_search.feature.search.ui.elements.DraftResponse
import com.simad.global_search.feature.search.ui.elements.SearchGridContent
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.input.LocalInitialSearchKeyboard
import com.simad.global_search.feature.search.ui.input.SearchEditor
import com.simad.global_search.feature.search.ui.input.SearchInputActions
import com.simad.global_search.feature.search.ui.input.insertMath
import com.simad.global_search.feature.search.ui.input.rememberSearchEditor
import com.simad.global_search.feature.search.ui.input.rememberSearchImeDismissal
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.gridItems
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.feature.search.ui.layout.rememberSearchSectionLayouts
import com.simad.global_search.feature.search.ui.presentation.calculationProblemText
import com.simad.global_search.feature.search.ui.state.SearchScreenState
import com.simad.global_search.feature.search.ui.state.rememberSearchGridGeneration
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.components.inputBottomInsets
import com.simad.global_search.ui.components.rankStartsAtLayoutStart
import com.simad.global_search.ui.navigation.LocalScreenReceivingInput
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.MotionBox
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun SearchScreen(
    uiState: SearchUiState,
    inputActions: SearchInputActions,
    onExpandSection: (SearchSource) -> Unit,
    onCollapseSection: (SearchSource) -> Boolean,
    columnActions: ColumnSuggestionActions? = null,
    screenState: SearchScreenState,
    active: Boolean,
    resultActions: SearchResultActions,
    onSubmitResult: (SearchResult) -> Unit,
    onOpenSettings: () -> Unit,
    onConfigureAccess: (SearchSource) -> Unit,
    editorInput: StateFlow<SearchInput>? = null,
    editorModifier: Modifier = Modifier,
    onMessageDismissed: (Long) -> Unit = {},
    onReplaceAvailable: ((String, Boolean) -> Unit) -> Unit = {},
) {
    var motionReady by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.appsReadyForInitialDisplay) {
        if (uiState.appsReadyForInitialDisplay && !motionReady) {
            withFrameNanos {}
            motionReady = true
        }
    }
    val viewport = screenState.viewport
    val editor = rememberSearchEditor(screenState.queryField)
    val focusManager = LocalFocusManager.current
    var fieldFocused by remember { mutableStateOf(false) }
    val queryResets = remember { Channel<String>(Channel.CONFLATED) }
    val latestViewport by rememberUpdatedState(viewport)
    LaunchedEffect(queryResets) {
        for (nextQuery in queryResets) latestViewport.resetPosition(nextQuery)
    }
    val keyboardDismissal = rememberSearchImeDismissal(active || LocalScreenReceivingInput.current)
    val calculation = uiState.calculation
    val focusedDraft = calculation.drafts.drafts
        .firstOrNull { it.id == calculation.focusedDraftId }
        .takeIf { calculation.workspaceVisible }

    var pendingDraftId by rememberSaveable { mutableStateOf<Int?>(null) }

    fun removeDraft(id: Int) {
        if (focusedDraft?.id == id) editor.focus.requestFocus()
        viewport.cancelReveal(SearchGridItem.Draft(id).key())
        editor.drafts.remove(id)
        inputActions.removeDraft(id)
    }
    if (active && calculation.workspaceVisible && calculation.drafts.drafts.any { it.id == pendingDraftId }) {
        val id = requireNotNull(pendingDraftId)
        InfoDialog(
            title = stringResource(R.string.confirm_remove_calculation),
            text = stringResource(R.string.confirm_remove_calculation_message),
            dismiss = { pendingDraftId = null },
            confirmLabel = stringResource(R.string.discard_draft),
            confirm = { removeDraft(id) },
            overKeyboard = true,
        )
    }

    val layout = uiState.sections
    val rankAtStart = rankStartsAtLayoutStart(uiState.preferences.leftHanded, LocalLayoutDirection.current)
    var gridWidth by remember { mutableIntStateOf(0) }
    val width = gridWidth - with(LocalDensity.current) { AppDimensions.SearchSideInset.roundToPx() } * 2
    val suggestion = if (columnActions != null && width > 0) {
        layout.sections.firstOrNull { it.canSuggestSingleColumn && needsSingleColumn(it.items, width) }?.source
    } else {
        null
    }
    val sections = rememberSearchSectionLayouts(layout, rankAtStart, suggestion)
    val entries = remember(sections) { sections.gridItems() }
    val results = remember(sections) { sections.flatMap { it.keyboardResults } }
    val primary = viewport.rememberSelectedResult(results).takeIf { focusedDraft == null }
    val density = LocalDensity.current
    val placement = remember(sections, entries, density) {
        searchPlacementLayout(sections, entries, density, SearchGridItem::key)
    }

    fun currentQuery(): String = editorInput?.value?.text ?: uiState.input.text

    fun editQuery(
        text: String,
        editQuery: (String) -> SearchTextEdit,
    ): SearchTextEdit {
        val previous = currentQuery()
        val edit = editQuery(text)
        if (previous != edit.text) queryResets.trySend(edit.text)
        return edit
    }

    fun editQueryField(
        value: TextFieldValue,
        edit: (String) -> SearchTextEdit,
    ) {
        editor.applyEdit(value, editQuery(value.text, edit))
    }

    SideEffect {
        onReplaceAvailable { query, select ->
            val selection = TextRange(if (select) 0 else query.length, query.length)
            editQueryField(TextFieldValue(query, selection), inputActions.editQuery)
        }
    }

    fun performKeyboardAction() {
        val currentQuery = currentQuery()
        if (editor.queryField.text.toString() != currentQuery) return
        when (inputActions.keyboardAction?.invoke() ?: calculation.keyboardAction) {
            SearchKeyboardAction.SubmitResult -> {
                if (currentQuery == uiState.input.text && uiState.resultsCurrent && focusedDraft == null) {
                    viewport.selectedResult(results)?.takeIf { uiState.hasCurrentResults(it.source) }?.let(onSubmitResult)
                }
            }

            SearchKeyboardAction.InsertLineBreak -> {
                val value = editor.value(currentQuery).insertMath("\n", cursorBack = 0)
                editQueryField(value, inputActions.editCalculationQuery)
            }
        }
    }

    MotionBox(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .inputBottomInsets(LocalInitialSearchKeyboard.current?.layoutHeight ?: 0)
            .onPreviewKeyEvent { event ->
                if (!active || focusedDraft != null || event.type != KeyEventType.KeyDown) {
                    false
                } else if (!fieldFocused) {
                    event.key == Key.Tab && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed &&
                        focusManager.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
                } else {
                    when (event.key) {
                        Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Tab -> {
                            val horizontal = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                            if ((results.isEmpty() && event.key != Key.Tab) || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed ||
                                (event.isShiftPressed && event.key != Key.Tab) || (horizontal && currentQuery().isNotEmpty())
                            ) {
                                return@onPreviewKeyEvent false
                            }
                            val forward = when (event.key) {
                                Key.Tab -> !event.isShiftPressed
                                Key.DirectionLeft -> !uiState.preferences.leftHanded
                                Key.DirectionRight -> uiState.preferences.leftHanded
                                else -> event.key == Key.DirectionUp
                            }
                            if (!viewport.moveSelection(results, up = forward) && event.key == Key.Tab) {
                                focusManager.moveFocus(if (forward) FocusDirection.Next else FocusDirection.Previous)
                            }
                            true
                        }

                        Key.Comma -> {
                            if (event.isCtrlPressed == event.isMetaPressed || event.isShiftPressed || event.isAltPressed) {
                                return@onPreviewKeyEvent false
                            }
                            if (event.nativeKeyEvent.repeatCount == 0) onOpenSettings()
                            true
                        }

                        Key.Enter, Key.NumPadEnter -> {
                            performKeyboardAction()
                            true
                        }

                        else -> {
                            false
                        }
                    }
                }
            },
    ) {
        val motion = rememberSearchSectionMotion(
            grid = viewport.grid,
            collapse = viewport.collapseMotion,
            placement = placement,
            appResultQuery = uiState.results.providers[SearchSource.APPS]
                ?.origin
                ?.query,
            enabled = motionReady && animationsEnabled(AnimationType.SEARCH_RESULTS),
            generation = rememberSearchGridGeneration(entries),
            selectedId = primary?.id,
        )
        Column(modifier = Modifier.fillMaxSize()) {
            SearchResultsGrid(
                viewport = viewport,
                sections = sections,
                entries = entries,
                motion = motion,
                active = active,
                keyboardDismissal = keyboardDismissal,
                onResultHover = if (active && focusedDraft == null) viewport::hoverResult else null,
                fieldOverlap = if (calculation.showControls) 0 else editor.height,
                emptyMessage = layout.emptyMessage,
                onOpenSettings = onOpenSettings,
                onConfigureAccess = onConfigureAccess,
                onAddDraft = { inputActions.addDraft()?.let { viewport.scrollToKey(SearchGridItem.Draft(it).key()) } },
                onExpandSection = onExpandSection,
                onCollapseSection = onCollapseSection,
                columnActions = columnActions,
                modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { gridWidth = it.width },
            ) { entry, modifier ->
                SearchGridContent(
                    entry = entry,
                    resultQuery = entry.result?.source?.let { uiState.sources[it]?.origin?.query },
                    selected = entry.result?.id == primary?.id && primary != null,
                    actions = resultActions,
                    calculationResultEnabled = entry.result?.source?.let(uiState::hasCurrentResults) == true,
                    onQueryReplacement = { text ->
                        editQueryField(TextFieldValue(text = text, selection = TextRange(text.length)), inputActions.replaceQuery)
                    },
                    draftContent = { item, draftModifier ->
                        val draft = item.draft
                        CalculationDraftSearchElement(
                            input = editor.drafts.value(draft),
                            number = item.number,
                            response = draft.response(uiState.copiedResult, inputActions.copyDraft),
                            requestFocus = active && focusedDraft?.id == draft.id,
                            numericKeyboard = calculation.numericKeyboard,
                            onFocus = { inputActions.focusDraft(draft.id) },
                            onInput = { editor.editDraft(draft.id, it, inputActions) },
                            onRemove = {
                                if (draft.text.isNotBlank()) pendingDraftId = draft.id else removeDraft(draft.id)
                            },
                            modifier = draftModifier,
                        )
                    },
                    modifier = modifier,
                )
            }
            SearchEditor(
                state = editor,
                displayedQuery = uiState.input.text,
                editorInput = editorInput,
                modifier = editorModifier.onFocusChanged { fieldFocused = it.isFocused },
                calculation = calculation,
                focusedDraft = focusedDraft,
                active = active,
                keyboardDismissal = keyboardDismissal,
                actions = inputActions,
                onQueryInput = { editQuery(it, inputActions.editQuery) },
                onQueryEdit = { editQueryField(it, inputActions.editQuery) },
                onKeyboardAction = ::performKeyboardAction,
            )
        }
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f)),
        )
        SearchResultStatus(
            message = uiState.message,
            sequence = uiState.messageSequence,
            onDismissed = onMessageDismissed,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(horizontal = AppDimensions.SearchSideInset)
                .padding(top = AppDimensions.CardInset),
        )
    }
    viewport.FollowLayout(
        entries = entries,
        expanded = layout.sections.filter { it.expanded }.mapTo(mutableSetOf()) { it.source },
    )
}

@Composable
internal fun SearchResultStatus(
    message: SearchMessage?,
    sequence: Long,
    onDismissed: (Long) -> Unit,
    modifier: Modifier,
) {
    val host = remember { SnackbarHostState() }
    val text = message?.let { stringResource(it.text) }
    val dismiss by rememberUpdatedState(onDismissed)
    LaunchedEffect(sequence, text) {
        if (text != null) {
            try {
                host.showSnackbar(message = text, withDismissAction = true, duration = SnackbarDuration.Short)
            } finally {
                dismiss(sequence)
            }
        }
    }
    SnackbarHost(hostState = host, modifier = modifier) { data ->
        val style = MaterialTheme.typography.bodyMedium
        val scale = with(LocalDensity.current) { style.fontSize.toDp().value / style.fontSize.value }
        val iconSize = AppDimensions.MenuActionIconSize * scale
        val actionSize = (iconSize + AppDimensions.CardInset * 2).coerceAtLeast(AppDimensions.ActionMinHeight)
        Surface(
            shape = RoundedCornerShape(actionSize / 2),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    data.visuals.message,
                    style = style,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = actionSize / 3, end = AppDimensions.IconTileGap)
                        .padding(vertical = AppDimensions.CardInset),
                )
                IconButton(onClick = data::dismiss, modifier = Modifier.size(actionSize)) {
                    Icon(
                        painter = painterResource(R.drawable.symbol_close),
                        contentDescription = stringResource(R.string.close_help),
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchDraft.response(
    copyFeedback: CopiedResult?,
    onCopy: (Int, String, String) -> Unit,
): DraftResponse? = assessment?.let { assessment ->
    val current = text == assessment.expression
    val answers = assessment.results.map { result ->
        DraftAnswer(
            display = result.answerDisplay(copyFeedback),
            onClick = if (current) ({ onCopy(id, assessment.expression, result.id) }) else null,
        )
    }
    val problem = assessment.problem?.let { calculationProblemText(it) }
    DraftResponse(answers, problem).takeIf { answers.isNotEmpty() || problem != null }
}
