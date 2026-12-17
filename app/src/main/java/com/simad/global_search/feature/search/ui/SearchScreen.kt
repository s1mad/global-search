package com.simad.global_search.feature.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.CopiedResult
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.answerDisplay
import com.simad.global_search.feature.search.ui.animations.rememberSearchSectionMotion
import com.simad.global_search.feature.search.ui.animations.searchPlacementLayout
import com.simad.global_search.feature.search.ui.elements.CalculationDraftSearchElement
import com.simad.global_search.feature.search.ui.elements.DraftAnswer
import com.simad.global_search.feature.search.ui.elements.DraftResponse
import com.simad.global_search.feature.search.ui.elements.SearchGridContent
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.input.SearchEditor
import com.simad.global_search.feature.search.ui.input.SearchInputActions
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
import com.simad.global_search.ui.theme.MotionBox
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.delay

private const val STARTUP_PROGRESS_DELAY_MS = 200L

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
) {
    var motionReady by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.appsReadyForInitialDisplay) {
        if (uiState.appsReadyForInitialDisplay && !motionReady) {
            withFrameNanos {}
            motionReady = true
        }
    }
    val viewport = screenState.viewport
    val editor = rememberSearchEditor(screenState.selection)
    val keyboardDismissal = rememberSearchImeDismissal(active || LocalScreenReceivingInput.current)
    val query = editor.value(uiState.input.text)
    val calculation = uiState.calculation
    val focusedDraft = calculation.drafts.drafts
        .firstOrNull { it.id == calculation.focusedDraftId }
        .takeIf { calculation.workspaceVisible }

    val layout = uiState.sections
    val loadingInitialResults = layout.showLoading && !uiState.displayReady && query.text.isBlank()
    var startupProgressVisible by remember { mutableStateOf(false) }
    LaunchedEffect(loadingInitialResults) {
        if (loadingInitialResults) {
            delay(STARTUP_PROGRESS_DELAY_MS)
            startupProgressVisible = true
        }
    }
    val rankAtStart = rankStartsAtLayoutStart(uiState.preferences.leftHanded, LocalLayoutDirection.current)
    val sections = rememberSearchSectionLayouts(layout, rankAtStart)
    val entries = remember(sections, layout.hasStatus) { sections.gridItems(showStatus = layout.hasStatus) }
    val results = remember(sections) { sections.flatMap { it.keyboardResults } }
    val primary = if (query.text.isNotBlank() && focusedDraft == null) viewport.selectedResult(results) else null
    val submit = primary?.takeIf { uiState.resultsCurrent && uiState.hasCurrentResults(it.source) }
    val density = LocalDensity.current
    val placement = remember(sections, entries, density) {
        searchPlacementLayout(sections, entries, density, SearchGridItem::key)
    }
    val motion = rememberSearchSectionMotion(
        grid = viewport.grid,
        collapse = viewport.collapseMotion,
        placement = placement,
        enabled = motionReady && animationsEnabled(AnimationType.SEARCH_RESULTS),
        generation = rememberSearchGridGeneration(entries),
        selectedId = primary?.id,
    )

    fun editQuery(
        value: TextFieldValue,
        insertedLineBreak: Boolean,
    ) {
        val edit = inputActions.editQuery(value.text, insertedLineBreak)
        if (edit == null) {
            submit?.let(onSubmitResult)
        } else {
            editor.applyEdit(value, edit)
            if (query.text != edit.text) viewport.resetPosition(nextQuery = edit.text)
        }
    }

    MotionBox(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .inputBottomInsets()
            .onPreviewKeyEvent { event ->
                if (!active || focusedDraft != null || results.isEmpty() || event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionUp, Key.DirectionDown -> {
                            viewport.moveSelection(results, up = event.key == Key.DirectionUp)
                            true
                        }

                        Key.Enter, Key.NumPadEnter -> {
                            !calculation.calculatorMode && submit?.let(onSubmitResult) != null
                        }

                        else -> {
                            false
                        }
                    }
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SearchResultsGrid(
                viewport = viewport,
                sections = sections,
                entries = entries,
                motion = motion,
                active = active,
                keyboardDismissal = keyboardDismissal,
                fieldOverlap = if (calculation.showControls) 0 else editor.height,
                measurementIdentity = uiState.results.query,
                status = uiState.message?.text,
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
                    selected = entry.result?.id == primary?.id && primary != null,
                    actions = resultActions,
                    calculationResultEnabled = entry.result?.source?.let(uiState::hasCurrentResults) == true,
                    onQueryReplacement = { text -> editQuery(TextFieldValue(text = text, selection = TextRange(text.length)), false) },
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
            SearchEditor(
                state = editor,
                query = query,
                searching = layout.showLoading && (!loadingInitialResults || startupProgressVisible),
                calculation = calculation,
                focusedDraft = focusedDraft,
                active = active,
                keyboardDismissal = keyboardDismissal,
                actions = inputActions,
                onQueryEdit = ::editQuery,
            )
        }
    }
    viewport.FollowLayout(
        entries = entries,
        results = results,
        expanded = layout.sections.filter { it.expanded }.mapTo(mutableSetOf()) { it.source },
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
