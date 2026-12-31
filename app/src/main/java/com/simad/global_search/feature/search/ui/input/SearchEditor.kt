package com.simad.global_search.feature.search.ui.input

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.presentation.SearchCalculation
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchKeyboardAction
import com.simad.global_search.feature.search.presentation.SearchTextEdit
import com.simad.global_search.ui.navigation.LocalScreenReceivingInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

internal class SearchEditorState(
    val queryField: TextFieldState,
    val drafts: SearchDraftEditor,
) {
    val focus = FocusRequester()
    var height by mutableIntStateOf(0)
    var clearedQuery by mutableStateOf<TextFieldValue?>(null)
    var acceptedText = queryField.text.toString()
        set(value) {
            clearedQuery = null
            field = value
        }

    fun value(query: String) = TextFieldValue(text = query, selection = queryField.selection)

    fun applyEdit(
        value: TextFieldValue,
        edit: SearchTextEdit,
    ) {
        val normalized = value.applyEdit(edit)
        acceptedText = normalized.text
        queryField.edit {
            if (normalized.text != asCharSequence().toString()) replace(0, length, normalized.text)
            selection = normalized.selection
        }
    }

    fun updateFromModel(text: String) {
        if (acceptedText != text) applyEdit(value(text), SearchTextEdit(text))
    }

    fun editDraft(
        id: Int,
        edit: TextFieldValue,
        actions: SearchInputActions,
    ) {
        drafts.edit(id, edit, actions.editDraft(id, edit.text))
    }
}

@Composable
internal fun rememberSearchEditor(queryField: TextFieldState): SearchEditorState {
    val drafts = rememberSearchDraftEditor()
    return remember(queryField, drafts) { SearchEditorState(queryField, drafts) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchEditor(
    state: SearchEditorState,
    displayedQuery: String,
    editorInput: StateFlow<SearchInput>?,
    calculation: SearchCalculation,
    focusedDraft: SearchDraft?,
    active: Boolean,
    keyboardDismissal: SearchImeDismissal,
    actions: SearchInputActions,
    onQueryInput: (String) -> SearchTextEdit?,
    onQueryEdit: (TextFieldValue) -> Unit,
    onKeyboardAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val publishedInput = editorInput?.collectAsStateWithLifecycle()
    val fallbackQuery by rememberUpdatedState(displayedQuery)
    val submitInput by rememberUpdatedState(onQueryInput)
    LaunchedEffect(state, editorInput, publishedInput) {
        snapshotFlow { publishedInput?.value?.text ?: fallbackQuery }.collect { text ->
            state.updateFromModel(editorInput?.value?.text ?: text)
        }
    }
    LaunchedEffect(state, editorInput) {
        snapshotFlow { state.queryField.text.toString() }.collect { text ->
            if (text != state.acceptedText) {
                val modelText = editorInput?.value?.text
                if (modelText != null && modelText != state.acceptedText) {
                    state.updateFromModel(modelText)
                } else {
                    val edit = submitInput(text)
                    when {
                        edit == null -> state.applyEdit(state.value(state.acceptedText), SearchTextEdit(state.acceptedText))
                        edit.text == text -> state.acceptedText = text
                        else -> state.applyEdit(state.value(text), edit)
                    }
                }
            }
        }
    }
    val inputTransformation = remember(state, editorInput) {
        InputTransformation {
            val text = asCharSequence().toString()
            if (!text.contentEquals(originalText)) {
                val modelText = editorInput?.value?.text
                val edit = if (modelText == null || modelText == state.acceptedText) submitInput(text) else null
                if (edit == null) {
                    revertAllChanges()
                } else {
                    state.acceptedText = edit.text
                    if (edit.text != text) {
                        val mappedSelection = TextRange(edit.offset(selection.start), edit.offset(selection.end))
                        replace(0, length, edit.text)
                        selection = mappedSelection
                    }
                }
            }
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val initialKeyboard = LocalInitialSearchKeyboard.current
    val view = LocalView.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val imeTarget = WindowInsets.imeAnimationTarget
    val fieldInteractions = remember { MutableInteractionSource() }
    LaunchedEffect(active, keyboardDismissal, fieldInteractions) {
        if (active) {
            fieldInteractions.interactions.collect { interaction ->
                if (interaction is PressInteraction.Release) keyboardDismissal.expectKeyboardOpening()
            }
        }
    }
    val clearedQuery = state.clearedQuery
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(state, clearedQuery, active) {
        if (clearedQuery == null) return@LaunchedEffect
        if (active) {
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 2000L,
                containsIcons = true,
                containsControls = true,
            ) ?: 2000L
            delay(timeout)
        }
        state.clearedQuery = null
    }
    SearchInputBar(
        query = state.queryField,
        inputTransformation = inputTransformation,
        focusRequester = state.focus,
        onClearQuery = {
            val text = state.queryField.text.toString()
            if (text.isNotEmpty() && text == (editorInput?.value?.text ?: displayedQuery)) {
                val previous = state.value(text)
                onQueryEdit(TextFieldValue())
                state.clearedQuery = previous
            }
        },
        onUndoClear = clearedQuery?.let { previous ->
            {
                if (state.clearedQuery == previous && state.queryField.text.isEmpty() && (editorInput?.value?.text ?: displayedQuery).isEmpty()) {
                    onQueryEdit(previous)
                }
            }
        },
        onKeyboardAction = onKeyboardAction,
        calculatorMode = calculation.calculatorMode,
        showCalculatorControls = calculation.showControls,
        numericKeyboard = calculation.numericKeyboard,
        onMathKeyboardToggle = actions.toggleNumericKeyboard,
        onInsertMath = { text, cursorBack ->
            if (focusedDraft != null) {
                val value = state.drafts.value(focusedDraft).insertMath(text, cursorBack)
                state.editDraft(focusedDraft.id, value, actions)
            } else {
                val current = editorInput?.value?.text ?: displayedQuery
                if (state.queryField.text.toString() == current) {
                    onQueryEdit(state.value(current).insertMath(text, cursorBack))
                }
            }
        },
        onFocus = { actions.focusDraft(null) },
        onHeightChanged = { state.height = it },
        fieldInteractions = fieldInteractions,
        fieldModifier = modifier.pointerInput(keyboardDismissal) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                keyboardDismissal.cancel()
            }
        },
    )
    if (active && calculation.drafts.focusedId == null && initialKeyboard != null) {
        SideEffect { initialKeyboard.requestFocusBeforeDraw { state.focus.requestFocus() } }
    }
    val receivingInput = LocalScreenReceivingInput.current
    val canRequestFocus = active || receivingInput
    LaunchedEffect(initialKeyboard, density, canRequestFocus) {
        if (canRequestFocus) initialKeyboard?.releaseReservation(view, ime, density)
    }
    val focusQuery = canRequestFocus && calculation.drafts.focusedId == null
    LaunchedEffect(focusQuery, initialKeyboard, keyboardDismissal) {
        if (focusQuery) {
            if (initialKeyboard?.consumeHiddenRestore() == true) return@LaunchedEffect
            keyboardDismissal.openAutomatically {
                val focused = (
                    initialKeyboard?.pending == true &&
                        (initialKeyboard.focusedBeforeDraw || state.focus.requestFocus())
                ) || run {
                    if (!receivingInput) withFrameNanos {}
                    state.focus.requestFocus()
                }
                if (!focused || initialKeyboard?.controlsInitialShow != true) keyboard?.show()
                if (focused) initialKeyboard?.finishOpening(view, ime, imeTarget, density) { keyboard?.show() }
            }
        }
    }
}

internal fun TextFieldValue.insertMath(
    symbol: String,
    cursorBack: Int,
): TextFieldValue {
    val position = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(position, text.length)
    if (symbol == ")" && position == end && text.getOrNull(position) == ')') {
        return copy(selection = TextRange(position + 1), composition = null)
    }
    val inserted = text.replaceRange(position, end, symbol).take(MAX_SEARCH_QUERY_LENGTH)
    return TextFieldValue(
        text = inserted,
        selection = TextRange((position + symbol.length - cursorBack).coerceIn(0, inserted.length)),
    )
}

internal class SearchDraftEditor(selectionState: MutableState<Map<Int, TextRange>>) {
    private var selections by selectionState
    private val composing = mutableStateMapOf<Int, TextRange>()

    fun value(draft: SearchDraft) = TextFieldValue(
        text = draft.text,
        selection = selections[draft.id] ?: TextRange(draft.text.length),
        composition = composing[draft.id],
    )

    fun edit(
        draftId: Int,
        value: TextFieldValue,
        edit: SearchTextEdit,
    ) {
        val normalized = value.applyEdit(edit)
        selections += draftId to normalized.selection
        val composition = normalized.composition
        if (composition == null) composing.remove(draftId) else composing[draftId] = composition
    }

    fun remove(draftId: Int) {
        selections -= draftId
        composing.remove(draftId)
    }
}

private val DraftSelectionsSaver = mapSaver<Map<Int, TextRange>>(
    save = { values -> values.mapKeys { it.key.toString() }.mapValues { intArrayOf(it.value.start, it.value.end) } },
    restore = { values ->
        values
            .mapNotNull { (key, value) ->
                val id = key.toIntOrNull() ?: return@mapNotNull null
                val offsets = value as? IntArray ?: return@mapNotNull null
                id to TextRange(offsets[0], offsets[1])
            }.toMap()
    },
)

@Composable
internal fun rememberSearchDraftEditor(): SearchDraftEditor {
    val selections = rememberSaveable(stateSaver = DraftSelectionsSaver) { mutableStateOf(emptyMap<Int, TextRange>()) }
    return remember(selections) { SearchDraftEditor(selections) }
}

internal fun TextFieldValue.applyEdit(edit: SearchTextEdit): TextFieldValue {
    if (edit.text == text) return this

    fun TextRange.remap() = TextRange(edit.offset(start), edit.offset(end))
    return copy(
        text = edit.text,
        selection = selection.remap(),
        composition = composition?.remap()?.takeUnless { it.collapsed },
    )
}

internal class SearchInputActions(
    val editQuery: (String) -> SearchTextEdit,
    val editCalculationQuery: (String) -> SearchTextEdit,
    val toggleNumericKeyboard: () -> Unit,
    val addDraft: () -> Int?,
    val focusDraft: (Int?) -> Unit,
    val editDraft: (Int, String) -> SearchTextEdit,
    val removeDraft: (Int) -> Unit,
    val copyDraft: (Int, String, String) -> Unit,
    val replaceQuery: (String) -> SearchTextEdit = editQuery,
    val keyboardAction: (() -> SearchKeyboardAction)? = null,
)
