package com.simad.global_search.feature.search.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.di.CpuDispatcher
import com.simad.global_search.feature.search.engine.SearchCoordinator
import com.simad.global_search.feature.search.engine.SearchUpdate
import com.simad.global_search.feature.search.model.ConversionAction
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultSelection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel(assistedFactory = SearchViewModel.Factory::class)
class SearchViewModel
    @AssistedInject
    constructor(
        coordinator: SearchCoordinator,
        private val preferences: PreferencesRepository,
        private val device: DeviceDataRepository,
        private val savedState: SavedStateHandle,
        websiteArtwork: WebsiteArtwork,
        @CpuDispatcher private val cpuDispatcher: CoroutineDispatcher = Dispatchers.Default,
        @Assisted initialQuery: String = "",
        @Assisted launchId: Int = 0,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                initialQuery: String,
                launchId: Int,
            ): SearchViewModel
        }

        internal val isNewLaunch = launchId != 0 && savedState.get<Int>(KEY_LAUNCH_ID) != launchId
        private val initialPreferences = preferences.state.value
        private val websiteIcons = websiteArtwork.observe()
        private val initialInput = if (isNewLaunch) SearchInput.start(initialQuery) else restoreInput(initialQuery)
        private val _uiState = MutableStateFlow(
            SearchUiState(
                input = initialInput,
                preferences = initialPreferences,
                device = device.state.value,
                websiteIcons = websiteIcons.value,
                calculation = SearchCalculation(
                    drafts = if (isNewLaunch) SearchDrafts() else savedState.get<ArrayList<String>>(KEY_DRAFTS)?.let(SearchDrafts::restore) ?: SearchDrafts(),
                    numericKeyboard = !isNewLaunch && savedState.get<Boolean>(KEY_NUMERIC_KEYBOARD) == true,
                ),
                expansion = if (isNewLaunch) null else savedState.get<ArrayList<String>>(KEY_EXPANSION)?.let(SearchExpansion::restore),
            ).let { initial ->
                val state = initial.copy(results = initial.session().emptyState())
                state.copy(calculation = state.calculation.prepare(state)).prepareSections()
            },
        )
        internal val uiState = _uiState.asStateFlow()

        private val sessions = MutableStateFlow(_uiState.value.session())
        private var latestUpdate: SearchUpdate? = null
        private var copyFeedback: Job? = null
        private var copySequence = 0L
        private val draftJobs = mutableMapOf<Int, Job>()

        internal fun resultForKeyboardSelection(
            displayedState: SearchUiState,
            result: SearchResult,
        ): SearchResult? = resultForKeyboardSelection(displayedState, uiState.value, result)

        internal fun actionForSelection(selection: SearchResultSelection): ResultAction? = actionForSelection(selection, uiState.value.preferences)

        internal fun changeConversion(
            result: SearchResult,
            action: ConversionAction,
        ): String? = changeConversion(result, action, _uiState.value.input)

        init {
            val state = _uiState.value
            if (isNewLaunch) saveInput(state)
            if (isNewLaunch) {
                savedState[KEY_LAUNCH_ID] = launchId
                savedState.remove<ArrayList<String>>(KEY_EXPANSION)
                savedState.remove<ArrayList<String>>(KEY_DRAFTS)
                savedState.remove<Boolean>(KEY_NUMERIC_KEYBOARD)
            }
            state.calculation.drafts.drafts
                .filter { it.text.isNotBlank() }
                .forEach(::assessDraft)
            viewModelScope.launch {
                preferences.state.collect { updated ->
                    publish(_uiState.value.copy(preferences = updated))
                }
            }
            viewModelScope.launch {
                SharingStarted
                    .WhileSubscribed(stopTimeoutMillis = 5000)
                    .command(_uiState.subscriptionCount)
                    .collectLatest { command ->
                        if (command == SharingCommand.START) {
                            coroutineScope {
                                launch { device.state.collect { publish(_uiState.value.copy(device = it)) } }
                                launch {
                                    websiteIcons.collect { icons ->
                                        val current = _uiState.value
                                        if (icons != current.websiteIcons) _uiState.value = current.copy(websiteIcons = icons).prepareSections(previous = current)
                                    }
                                }
                                coordinator.search(sessions).collect { update ->
                                    if (update.session == sessions.value) {
                                        latestUpdate = update
                                        publish(_uiState.value)
                                    }
                                }
                            }
                        }
                    }
            }
        }

        internal fun expandSection(source: SearchSource) {
            val current = _uiState.value
            val expansion = current.expandSection(source) ?: return
            publish(current.copy(expansion = expansion))
        }

        internal fun collapseSection(source: SearchSource): Boolean {
            val current = _uiState.value
            val expansion = current.collapseSection(source) ?: return false
            publish(current.copy(expansion = expansion))
            return true
        }

        internal fun editQuery(
            text: String,
            insertedLineBreak: Boolean,
        ): SearchTextEdit? {
            val edit = _uiState.value.calculation.edit(text, insertedLineBreak) ?: return null
            if (edit.text != _uiState.value.input.text) onEvent(SearchEvent.QueryChanged(edit.text))
            return edit
        }

        internal fun toggleNumericKeyboard() {
            setCalculation(_uiState.value.calculation.let { it.copy(numericKeyboard = !it.numericKeyboard) })
        }

        internal fun addDraft(): Int? {
            val current = _uiState.value.calculation
            if (!current.workspaceVisible) return null
            val drafts = current.drafts.add() ?: return null
            setCalculation(current.copy(drafts = drafts))
            return drafts.focusedId
        }

        internal fun removeDraft(id: Int) {
            val current = _uiState.value.calculation
            draftJobs.remove(id)?.cancel()
            setCalculation(current.copy(drafts = current.drafts.remove(id)))
        }

        internal fun focusDraft(id: Int?) {
            val current = _uiState.value.calculation
            if (id != null && current.drafts.drafts.none { it.id == id }) return
            if (current.drafts.focusedId != id) setCalculation(current.copy(drafts = current.drafts.copy(focusedId = id)))
        }

        internal fun editDraft(
            id: Int,
            text: String,
        ): SearchTextEdit {
            val edit = normalizeCalculation(text)
            val calculation = _uiState.value.calculation
            val draft = calculation.drafts.drafts.firstOrNull { it.id == id } ?: return edit
            if (draft.text == edit.text) return edit
            val changed = draft.copy(text = edit.text, assessment = draft.assessment.takeUnless { edit.text.isBlank() })
            setCalculation(calculation.copy(drafts = calculation.drafts.update(id) { changed }))
            draftJobs.remove(id)?.cancel()
            if (changed.text.isNotBlank()) assessDraft(changed)
            return edit
        }

        internal fun draftAnswer(
            id: Int,
            expression: String,
            resultId: String,
        ): SearchResult? {
            val draft = _uiState.value.calculation.drafts.drafts
                .firstOrNull { it.id == id && it.text == expression } ?: return null
            return draft.assessment
                ?.takeIf { it.expression == expression }
                ?.results
                ?.firstOrNull { it.id == resultId }
        }

        private fun assessDraft(draft: SearchDraft) {
            draftJobs[draft.id] = viewModelScope.launch {
                val assessment = withContext(cpuDispatcher) { draft.assess() }
                val current = _uiState.value.calculation
                val drafts = current.drafts.update(draft.id) { saved ->
                    if (saved.text == draft.text) saved.copy(assessment = assessment) else saved
                }
                if (drafts != current.drafts) publish(_uiState.value.copy(calculation = current.copy(drafts = drafts)))
            }
        }

        private fun setCalculation(calculation: SearchCalculation) {
            savedState[KEY_DRAFTS] = calculation.drafts.save()
            savedState[KEY_NUMERIC_KEYBOARD] = calculation.numericKeyboard
            publish(_uiState.value.copy(calculation = calculation))
        }

        fun onEvent(event: SearchEvent) {
            when (event) {
                is SearchEvent.QueryChanged -> {
                    changeInput(clearMessage = true) { it.changeQuery(event.query) }
                }

                is SearchEvent.ResultOpened -> {
                    val query = event.query ?: _uiState.value.input.text
                    if (event.result.source != SearchSource.SMS && SearchInput.start(query).parsed.source != SearchSource.SMS) {
                        preferences.record(
                            id = event.result.id,
                            title = event.result.title,
                            source = event.result.source,
                            query = query,
                        )
                    }
                    val text = when (val action = event.result.action) {
                        is ResultAction.Copy -> action.text
                        is ResultAction.CopyContactNumber -> action.text
                        else -> null
                    }
                    publish(
                        _uiState.value.copy(
                            message = event.message,
                            copiedResult = text?.let {
                                CopiedResult(
                                    id = event.result.id,
                                    text = it,
                                    sequence = ++copySequence,
                                    conversionSide = (event.result.action as? ResultAction.Copy)?.conversionSide,
                                )
                            },
                        ),
                    )
                    copyFeedback?.cancel()
                    if (text != null) {
                        copyFeedback = viewModelScope.launch {
                            delay(1500)
                            publish(_uiState.value.copy(copiedResult = null))
                        }
                    }
                }

                is SearchEvent.MessageShown -> {
                    publish(_uiState.value.copy(message = event.message))
                }

                SearchEvent.RefreshFiles -> {
                    viewModelScope.launch { device.refreshFiles() }
                }
            }
        }

        private fun publish(state: SearchUiState) {
            val session = state.session()
            val update = latestUpdate
            val current = update?.session == session
            val displayed = update?.forSession(session) ?: session.emptyState()
            val candidate = state.copy(results = displayed, resultsCurrent = current)
            val expansion = candidate.expansion?.withCurrentResults(candidate)
            if (expansion != candidate.expansion || expansion?.save() != savedState.get<ArrayList<String>>(KEY_EXPANSION)) {
                savedState[KEY_EXPANSION] = expansion?.save()
            }
            _uiState.value = candidate
                .copy(
                    displayReady = candidate.displayReady || candidate.appsReadyForInitialDisplay,
                    expansion = expansion,
                    calculation = candidate.calculation.prepare(candidate),
                ).prepareSections(previous = _uiState.value)
            sessions.value = session
        }

        private fun changeInput(
            clearMessage: Boolean = false,
            transform: (SearchInput) -> SearchInput,
        ) {
            val previous = _uiState.value
            val next = transform(previous.input)
            val queryChanged = next.text != previous.input.text
            val updated = previous.copy(
                input = next,
                message = if (clearMessage) null else previous.message,
                copiedResult = if (queryChanged) null else previous.copiedResult,
                calculation = if (queryChanged && next.text.isBlank()) previous.calculation.copy(numericKeyboard = false) else previous.calculation,
            )
            saveInput(updated)
            savedState[KEY_NUMERIC_KEYBOARD] = updated.calculation.numericKeyboard
            publish(updated)
        }

        private fun saveInput(state: SearchUiState) {
            val input = state.input
            savedState[KEY_QUERY] = input.text
        }

        private fun restoreInput(initialQuery: String) = SearchInput.start(savedState.get<String>(KEY_QUERY) ?: initialQuery)

        private companion object {
            const val KEY_LAUNCH_ID = "launchId"
            const val KEY_QUERY = "query"
            const val KEY_EXPANSION = "searchExpansion"
            const val KEY_DRAFTS = "calculationDrafts"
            const val KEY_NUMERIC_KEYBOARD = "numericKeyboard"
        }
    }
