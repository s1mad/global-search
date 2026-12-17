package com.simad.global_search.feature.defaultsearch

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class DefaultSearchPage { SearchSettings, XiaomiLauncher }

internal data class DefaultSearchTarget(
    val page: DefaultSearchPage,
    val packageName: String,
    val className: String,
)

internal data class DefaultSearchAvailability(
    val selected: Boolean,
    val target: DefaultSearchTarget?,
    val isXiaomiLauncher: Boolean,
)

internal data class DefaultSearchDialog(
    val sessionId: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val extra: Int? = null,
    val target: DefaultSearchTarget? = null,
)

@HiltViewModel
internal class DefaultSearchViewModel internal constructor(
    private val savedState: SavedStateHandle,
    private val inspect: suspend () -> DefaultSearchAvailability,
) : ViewModel() {
    @Inject
    constructor(
        savedState: SavedStateHandle,
        system: DefaultSearchSystem,
    ) : this(savedState, system::inspect)

    private enum class DialogMode { Manual, Failed }

    private val dialog = MutableStateFlow<DefaultSearchDialog?>(null)
    val state = dialog.asStateFlow()
    private var sessionId: Int? = null
    private var dialogLoading: Job? = null

    fun startSession(
        id: Int,
        restored: Boolean,
    ) {
        if (isCurrent(id)) return
        val restoredMode = savedState
            .get<String>(KEY_MODE)
            ?.takeIf { restored && savedState.get<Int>(KEY_SESSION) == id }
            ?.let { name -> DialogMode.entries.firstOrNull { it.name == name } }
        sessionId = id
        dismiss(id)
        if (restoredMode != null) showDialog(id, restoredMode)
    }

    fun isCurrent(id: Int): Boolean = sessionId == id

    fun openFromSettings(id: Int) {
        if (isCurrent(id)) showDialog(id, DialogMode.Manual)
    }

    fun dismiss(id: Int) {
        if (!isCurrent(id)) return
        dialogLoading?.cancel()
        dialog.value = null
        savedState.remove<String>(KEY_MODE)
        savedState.remove<Int>(KEY_SESSION)
    }

    fun openManualSettings(
        id: Int,
        target: DefaultSearchTarget,
        @StringRes extra: Int?,
        open: (DefaultSearchTarget) -> Boolean,
    ) {
        if (!isCurrent(id)) return
        if (!open(target)) settingsLaunchFailed(id, extra)
    }

    private fun settingsLaunchFailed(
        id: Int,
        @StringRes extra: Int?,
    ) {
        saveMode(id, DialogMode.Failed)
        dialog.value = DefaultSearchDialog(id, R.string.default_search_title, R.string.default_search_unavailable, extra = extra)
    }

    private fun saveMode(
        id: Int,
        mode: DialogMode,
    ) {
        savedState[KEY_MODE] = mode.name
        savedState[KEY_SESSION] = id
    }

    private fun showDialog(
        id: Int,
        mode: DialogMode,
    ) {
        dialogLoading?.cancel()
        saveMode(id, mode)
        dialogLoading = viewModelScope.launch {
            val availability = inspect()
            if (!isCurrent(id)) return@launch
            val target = availability.target.takeIf { mode == DialogMode.Manual && !availability.selected }
            val body = when {
                mode == DialogMode.Failed -> R.string.default_search_unavailable
                availability.selected -> R.string.default_search_selected
                target != null -> target.instructions()
                availability.isXiaomiLauncher -> R.string.default_search_xiaomi_instructions
                else -> R.string.default_search_unavailable
            }
            val hint = R.string.default_search_xiaomi_instructions.takeIf {
                availability.isXiaomiLauncher && body != R.string.default_search_xiaomi_instructions
            }
            dialog.value = DefaultSearchDialog(id, R.string.default_search_title, body, extra = hint, target = target)
        }
    }

    @StringRes
    private fun DefaultSearchTarget.instructions(): Int = when (page) {
        DefaultSearchPage.SearchSettings -> R.string.default_search_direct
        DefaultSearchPage.XiaomiLauncher -> R.string.default_search_xiaomi_direct
    }

    private companion object {
        const val KEY_MODE = "defaultSearchDialog"
        const val KEY_SESSION = "defaultSearchSession"
    }
}
