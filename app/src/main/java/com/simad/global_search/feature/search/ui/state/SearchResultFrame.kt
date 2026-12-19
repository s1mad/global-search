package com.simad.global_search.feature.search.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.simad.global_search.feature.search.presentation.SearchUiState

internal class SearchResultFrame(initial: SearchUiState) {
    private var displayed = initial
    private var edit by mutableStateOf<Edit?>(null)
    private var drawn by mutableStateOf(Draw(initial.inputRevision, initial.inputRevision))

    fun edited(
        text: String,
        revision: Long?,
    ) {
        edit = revision?.let { Edit(text, it) }
    }

    fun stateForDisplay(
        latest: SearchUiState,
        restoringKeyboard: Boolean = false,
    ): SearchUiState {
        if (restoringKeyboard && displayed.input.text.isNotEmpty() && latest.input.text.isEmpty() &&
            latest.device == displayed.device && latest.preferences == displayed.preferences
        ) {
            return displayed
        }
        val pending = Snapshot.withoutReadObservation { edit } ?: return latest
        if (latest.inputRevision > displayed.inputRevision && latest.inputRevision <= pending.revision &&
            latest.device == displayed.device && latest.preferences == displayed.preferences
        ) {
            val lastDraw = drawn
            if (lastDraw.revision < latest.inputRevision && lastDraw.readyRevision <= displayed.inputRevision) return displayed
        }
        return latest
    }

    fun displayed(state: SearchUiState) {
        displayed = state
    }

    fun editorDrawn(
        readyRevision: Long,
        text: () -> CharSequence,
    ) {
        val pending = edit ?: return
        if (pending.text.contentEquals(text())) drawn = Draw(pending.revision, readyRevision)
    }

    private data class Draw(
        val revision: Long,
        val readyRevision: Long,
    )

    private data class Edit(
        val text: String,
        val revision: Long,
    )
}
