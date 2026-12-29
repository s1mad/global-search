package com.simad.global_search.feature.search.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.di.CpuDispatcher
import com.simad.global_search.feature.search.engine.SearchCoordinator
import com.simad.global_search.feature.search.engine.SearchUpdate
import com.simad.global_search.feature.search.engine.searchConfiguration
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
        private val _editorInput = MutableStateFlow(initialInput)
        internal val editorInput = _editorInput.asStateFlow()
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
                state.copy(calculation = state.prepareCalculation()).prepareSections()
            },
        )
        internal val uiState = _uiState.asStateFlow()

        private val sessions = MutableStateFlow(_uiState.value.session())
        internal val pendingInputRevision: Long?
            get() = sessions.value.inputRevision.takeUnless { it == _uiState.value.inputRevision }

        private var displayedUpdate: SearchUpdate? = null
        private var copyFeedback: Job? = null
        private var copySequence = 0L
        private val draftJobs = mutableMapOf<Int, Job>()

        internal fun resultForKeyboardSelection(
            displayedState: SearchUiState,
            result: SearchResult,
        ): SearchResult? {
            val current = _uiState.value
            if (current.session() != sessions.value) return null
            val latest = current.copy(preferences = preferences.state.value, device = device.state.value)
            return resultForKeyboardSelection(displayedState, latest, result)
        }

        internal fun actionForSelection(selection: SearchResultSelection): ResultAction? = actionForSelection(selection, uiState.value.preferences)

        internal fun changeConversion(
            result: SearchResult,
            action: ConversionAction,
        ): String? {
            if (_uiState.value.session() != sessions.value) return null
            return changeConversion(result, action, editorInput.value)
        }

        init {
            val state = _uiState.value
            if (isNewLaunch) saveInput(initialInput)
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
                    val configuration = updated.searchConfiguration()
                    val updatedState = _uiState.value.copy(preferences = updated)
                    if (configuration != sessions.value.configuration) {
                        sessions.value = sessions.value.copy(configuration = configuration)
                        publishInput(updatedState)
                    } else {
                        publish(updatedState)
                    }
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
                                        publishInput(_uiState.value, update)
                                    }
                                }
                            }
                        }
                    }
            }
        }

        internal fun dismissColumnSuggestion() {
            preferences.update { it.copy(columnSuggestionDismissed = true) }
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

        internal fun editQuery(text: String): SearchTextEdit = applyQueryEdit(_uiState.value.calculation.edit(text), manual = true)

        internal fun replaceQuery(text: String): SearchTextEdit = applyQueryEdit(_uiState.value.calculation.edit(text))

        internal fun editCalculationQuery(text: String): SearchTextEdit = applyQueryEdit(normalizeCalculation(text))

        private fun applyQueryEdit(
            edit: SearchTextEdit,
            manual: Boolean = false,
        ): SearchTextEdit {
            val next = SearchInput.start(edit.text)
            if (next != editorInput.value || (!manual && pendingInputRevision != null)) {
                changeInput(next, manual = manual)
            }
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

        private fun SearchUiState.prepareCalculation(): SearchCalculation {
            val prepared = calculation.prepare(this)
            if (prepared.workspaceVisible || prepared.drafts.focusedId == null) return prepared
            val drafts = prepared.drafts.copy(focusedId = null)
            savedState[KEY_DRAFTS] = drafts.save()
            return prepared.copy(drafts = drafts)
        }

        private fun setCalculation(calculation: SearchCalculation) {
            savedState[KEY_DRAFTS] = calculation.drafts.save()
            savedState[KEY_NUMERIC_KEYBOARD] = calculation.numericKeyboard
            publish(_uiState.value.copy(calculation = calculation))
        }

        internal fun dismissMessage(sequence: Long) {
            val state = _uiState.value
            if (state.messageSequence == sequence && state.message != null) publish(state.copy(message = null))
        }

        fun onEvent(event: SearchEvent) {
            when (event) {
                is SearchEvent.QueryChanged -> {
                    changeInput(SearchInput.start(event.query))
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
                    val text = when (event.result.action) {
                        is ResultAction.Copy -> event.result.action.text
                        is ResultAction.CopyContactNumber -> event.result.action.text
                        else -> null
                    }
                    publish(
                        _uiState.value.copy(
                            message = event.message,
                            messageSequence = _uiState.value.messageSequence + 1,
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
                    publish(_uiState.value.copy(message = event.message, messageSequence = _uiState.value.messageSequence + 1))
                }
            }
        }

        private fun publish(
            state: SearchUiState,
            update: SearchUpdate? = null,
        ) {
            if (update != null) {
                displayedUpdate = displayedUpdate?.let(update::keepPendingSectionsFrom) ?: update
            }
            val session = state.session()
            val displayed = displayedUpdate
            val candidate = state.copy(
                results = displayed?.forSession(session) ?: session.emptyState(),
                resultsCurrent = displayed?.session == session,
            )
            val expansion = candidate.expansion?.withCurrentResults(candidate)
            if (expansion != candidate.expansion || expansion?.save() != savedState.get<ArrayList<String>>(KEY_EXPANSION)) {
                savedState[KEY_EXPANSION] = expansion?.save()
            }
            val prepared = candidate
                .copy(
                    displayReady = candidate.displayReady || candidate.appsReadyForInitialDisplay,
                    expansion = expansion,
                    calculation = candidate.prepareCalculation(),
                ).prepareSections(previous = _uiState.value)
            _uiState.value = if (session != sessions.value && !prepared.sections.showLoading) {
                prepared.copy(sections = prepared.sections.copy(showLoading = true))
            } else {
                prepared
            }
        }

        private fun changeInput(
            next: SearchInput,
            manual: Boolean = false,
        ) {
            val currentInput = editorInput.value
            val state = _uiState.value
            val changed = next != currentInput
            saveInput(next)
            if (changed) {
                val current = sessions.value
                sessions.value = current.copy(input = next, inputRevision = current.inputRevision + 1)
                _editorInput.value = next
            }
            val feedback = state.copy(message = null, copiedResult = state.copiedResult.takeUnless { changed })
            if (changed && manual && canKeepDisplayedInput(currentInput, next, state)) {
                _uiState.value = feedback.copy(sections = feedback.sections.copy(showLoading = true))
            } else {
                publishInput(feedback)
            }
        }

        private fun canKeepDisplayedInput(
            previous: SearchInput,
            next: SearchInput,
            state: SearchUiState,
        ): Boolean {
            if (state.sections.sections.isEmpty()) return false
            if (next.parsed.query.isBlank() || next.parsed.source != previous.parsed.source || state.calculation.calculatorMode) return false
            if (next.parsed.source == SearchSource.CALCULATOR || next.parsed.source == SearchSource.CONVERTER) return false
            if (next.parsed.source != null) return true
            val calculator = SearchSource.CALCULATOR in state.preferences.enabled
            val converter = SearchSource.CONVERTER in state.preferences.enabled
            val term = next.parsed.query.trimStart()
            if ((calculator || converter) && term.first().isDigit()) return false
            if (calculator && MathInput.looksLikeCalculation(term)) return false
            return !converter || !conversionPrefix.containsMatchIn(term)
        }

        private fun publishInput(
            state: SearchUiState,
            update: SearchUpdate? = null,
        ) {
            val session = sessions.value
            val calculation = if (session.input != state.input && session.input.text.isBlank()) {
                savedState[KEY_NUMERIC_KEYBOARD] = false
                state.calculation.copy(numericKeyboard = false)
            } else {
                state.calculation
            }
            publish(state.copy(input = session.input, inputRevision = session.inputRevision, calculation = calculation), update)
        }

        private fun saveInput(input: SearchInput) {
            savedState[KEY_QUERY] = input.text
        }

        private fun restoreInput(initialQuery: String) = SearchInput.start(savedState.get<String>(KEY_QUERY) ?: initialQuery)

        private companion object {
            val conversionPrefix = Regex("""^(?:[\p{L}]*[\p{Sc}◎°]|[+−–.(\-]\s*\d|[\p{L}]+\s+[+−–\-]?\d)""")
            const val KEY_LAUNCH_ID = "launchId"
            const val KEY_QUERY = "query"
            const val KEY_EXPANSION = "searchExpansion"
            const val KEY_DRAFTS = "calculationDrafts"
            const val KEY_NUMERIC_KEYBOARD = "numericKeyboard"
        }
    }
