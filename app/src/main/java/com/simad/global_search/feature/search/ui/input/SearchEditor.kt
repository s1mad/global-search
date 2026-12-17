package com.simad.global_search.feature.search.ui.input

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.feature.search.presentation.SearchCalculation
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.presentation.SearchTextEdit
import com.simad.global_search.ui.navigation.LocalScreenReceivingInput

internal class SearchEditorState(
    selectionState: MutableState<TextRange>,
    val drafts: SearchDraftEditor,
) {
    val focus = FocusRequester()
    var height by mutableIntStateOf(0)
    private var selection by selectionState
    private var composition by mutableStateOf<TextRange?>(null)

    fun value(query: String) = TextFieldValue(text = query, selection = selection, composition = composition)

    fun applyEdit(
        edit: TextFieldValue,
        normalized: SearchTextEdit,
    ) {
        val value = edit.applyEdit(normalized)
        selection = value.selection
        composition = value.composition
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
internal fun rememberSearchEditor(selection: MutableState<TextRange>): SearchEditorState {
    val drafts = rememberSearchDraftEditor()
    return remember(selection, drafts) { SearchEditorState(selection, drafts) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchEditor(
    state: SearchEditorState,
    query: TextFieldValue,
    searching: Boolean,
    calculation: SearchCalculation,
    focusedDraft: SearchDraft?,
    active: Boolean,
    keyboardDismissal: SearchImeDismissal,
    actions: SearchInputActions,
    onQueryEdit: (TextFieldValue, Boolean) -> Unit,
) {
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
    SearchInputBar(
        query = query,
        focusRequester = state.focus,
        onQueryChange = { edit ->
            val insertedLineBreak = edit.text.getOrNull(query.selection.min) == '\n' &&
                edit.text == query.text.replaceRange(query.selection.min, query.selection.max, "\n")
            onQueryEdit(edit, insertedLineBreak)
        },
        onSubmit = { onQueryEdit(query, true) },
        searching = searching,
        calculatorMode = calculation.calculatorMode,
        showCalculatorControls = calculation.showControls,
        numericKeyboard = calculation.numericKeyboard,
        onMathKeyboardToggle = actions.toggleNumericKeyboard,
        onInsertMath = { text, cursorBack ->
            if (focusedDraft != null) {
                val value = state.drafts.value(focusedDraft).insertMath(text, cursorBack)
                state.editDraft(focusedDraft.id, value, actions)
            } else {
                onQueryEdit(query.insertMath(text, cursorBack), false)
            }
        },
        onFocus = { actions.focusDraft(null) },
        onHeightChanged = { state.height = it },
        fieldInteractions = fieldInteractions,
        fieldModifier = Modifier.pointerInput(keyboardDismissal) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                keyboardDismissal.cancel()
            }
        },
    )
    if (active && calculation.focusedDraftId == null && initialKeyboard != null) {
        SideEffect { initialKeyboard.requestFocusBeforeDraw { state.focus.requestFocus() } }
    }
    val receivingInput = LocalScreenReceivingInput.current
    val canRequestFocus = active || receivingInput
    LaunchedEffect(canRequestFocus, initialKeyboard, keyboardDismissal) {
        if (canRequestFocus && calculation.focusedDraftId == null) {
            keyboardDismissal.openAutomatically {
                val focused = (
                    initialKeyboard?.pending == true &&
                        (initialKeyboard.focusedBeforeDraw || state.focus.requestFocus())
                ) || run {
                    if (!receivingInput) withFrameNanos {}
                    state.focus.requestFocus()
                }
                keyboard?.show()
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
    val editQuery: (String, Boolean) -> SearchTextEdit?,
    val toggleNumericKeyboard: () -> Unit,
    val addDraft: () -> Int?,
    val focusDraft: (Int?) -> Unit,
    val editDraft: (Int, String) -> SearchTextEdit,
    val removeDraft: (Int) -> Unit,
    val copyDraft: (Int, String, String) -> Unit,
)
