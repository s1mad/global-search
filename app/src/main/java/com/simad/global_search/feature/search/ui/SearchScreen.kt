package com.simad.global_search.feature.search.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
import com.simad.global_search.ui.components.inputBottomInsets
import com.simad.global_search.ui.components.rankStartsAtLayoutStart
import com.simad.global_search.ui.navigation.LocalScreenReceivingInput
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.MotionBox
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun SearchScreen(
    uiState: SearchUiState,
    inputActions: SearchInputActions,
    onExpandSection: (SearchSource) -> Unit,
    onCollapseSection: (SearchSource) -> Boolean,
    screenState: SearchScreenState,
    active: Boolean,
    resultActions: SearchResultActions,
    onSubmitResult: (SearchResult) -> Unit,
    onOpenSettings: () -> Unit,
    onConfigureAccess: (SearchSource) -> Unit,
    editorInput: StateFlow<SearchInput>? = null,
    editorModifier: Modifier = Modifier,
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

    val layout = uiState.sections
    val rankAtStart = rankStartsAtLayoutStart(uiState.preferences.leftHanded, LocalLayoutDirection.current)
    val sections = rememberSearchSectionLayouts(layout, rankAtStart)
    val entries = remember(sections) { sections.gridItems() }
    val results = remember(sections) { sections.flatMap { it.keyboardResults } }
    val primary = if (uiState.input.text.isNotBlank() && focusedDraft == null) viewport.selectedResult(results) else null
    val submit = primary?.takeIf { uiState.resultsCurrent && uiState.hasCurrentResults(it.source) }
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
                if (currentQuery == uiState.input.text) submit?.let(onSubmitResult)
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
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .inputBottomInsets(LocalInitialSearchKeyboard.current?.layoutHeight ?: 0)
            .onPreviewKeyEvent { event ->
                if (!active || focusedDraft != null || event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionUp, Key.DirectionDown -> {
                            if (results.isNotEmpty()) viewport.moveSelection(results, up = event.key == Key.DirectionUp)
                            results.isNotEmpty()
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
                fieldOverlap = if (calculation.showControls) 0 else editor.height,
                emptyMessage = layout.emptyMessage,
                onOpenSettings = onOpenSettings,
                onConfigureAccess = onConfigureAccess,
                onAddDraft = { inputActions.addDraft()?.let { viewport.scrollToKey(SearchGridItem.Draft(it).key()) } },
                onExpandSection = onExpandSection,
                onCollapseSection = onCollapseSection,
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
                            response = draft.response(uiState.copiedResult, inputActions.copyDraft),
                            requestFocus = active && focusedDraft?.id == draft.id,
                            numericKeyboard = calculation.numericKeyboard,
                            onFocus = { inputActions.focusDraft(draft.id) },
                            onInput = { editor.editDraft(draft.id, it, inputActions) },
                            onRemove = {
                                if (focusedDraft?.id == draft.id) editor.focus.requestFocus()
                                viewport.cancelReveal(item.key())
                                editor.drafts.remove(draft.id)
                                inputActions.removeDraft(draft.id)
                            },
                            modifier = draftModifier,
                        )
                    },
                    modifier = modifier,
                )
            }
            SearchResultStatus(uiState.message)
            SearchEditor(
                state = editor,
                displayedQuery = uiState.input.text,
                editorInput = editorInput,
                modifier = editorModifier,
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
    }
    viewport.FollowLayout(
        entries = entries,
        expanded = layout.sections.filter { it.expanded }.mapTo(mutableSetOf()) { it.source },
    )
}

@Composable
private fun SearchResultStatus(message: SearchMessage?) {
    if (!animationsEnabled(AnimationType.SEARCH_RESULTS)) {
        if (message != null) SearchErrorText(message)
        return
    }
    val transition = updateTransition(targetState = message, label = "Search error")
    TrackLayoutReflow(running = transition.currentState != message || transition.isRunning)
    transition.AnimatedContent(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.BottomCenter,
        transitionSpec = {
            (fadeIn(AppMotion.spatial()) togetherWith fadeOut(AppMotion.spatial()))
                .using(SizeTransform { _, _ -> AppMotion.spatial() })
        },
    ) { displayed ->
        if (displayed != null) SearchErrorText(displayed)
    }
}

@Composable
private fun SearchErrorText(message: SearchMessage) {
    Text(
        text = stringResource(message.text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = AppDimensions.SearchSideInset, vertical = AppDimensions.SearchResultGap)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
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
