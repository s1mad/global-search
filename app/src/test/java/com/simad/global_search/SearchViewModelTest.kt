package com.simad.global_search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.math.conversion.CurrencyConverter
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.SourceStatus
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.feature.search.engine.SearchCoordinator
import com.simad.global_search.feature.search.model.ConversionAction
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.CurrencyResolution
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchEvent
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.presentation.SearchViewModel
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val models = mutableListOf<SearchViewModel>()
    private val preferences = FakePreferences()
    private val device = FakeDeviceData()
    private var searches = 0
    private var beforeResults: suspend (SearchRequest) -> Unit = {}
    private val apps = object : SearchProvider {
        override val source = SearchSource.APPS

        override fun search(request: SearchRequest) = flow {
            searches++
            beforeResults(request)
            emit(
                listOf(
                    SearchResult(
                        "app",
                        request.query,
                        "",
                        source,
                        1,
                        ResultAction.Copy(request.query),
                    ),
                ),
            )
            awaitCancellation()
        }
    }

    private fun TestScope.model(
        savedState: SavedStateHandle = SavedStateHandle(),
        providers: Set<SearchProvider> = setOf(apps),
        collectImmediately: Boolean = true,
        initialQuery: String = "",
        launchId: Int = 0,
    ): SearchViewModel {
        val model = SearchViewModel(
            SearchCoordinator(
                providers,
                main.dispatcher,
            ),
            preferences,
            device,
            savedState,
            websiteArtwork = WebsiteArtwork { MutableStateFlow(emptyMap()) },
            cpuDispatcher = main.dispatcher,
            initialQuery = initialQuery,
            launchId = launchId,
        )
        models += model
        if (collectImmediately) {
            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler),
            ) { model.uiState.collect() }
        }
        runCurrent()
        return model
    }

    @After
    fun clear() {
        models.forEach { it.viewModelScope.cancel() }
    }

    @Test
    fun dismissingAColumnSuggestionSuppressesItAcrossSources() = runTest {
        val model = model()
        val initial = preferences.state.value
        model.dismissColumnSuggestion()
        val dismissed = initial.copy(columnSuggestionDismissed = true)
        assertEquals(dismissed, preferences.state.value)
        assertFalse(ResultColumns.editableSources.any(dismissed::canSuggestSingleColumn))
        model.dismissColumnSuggestion()
        assertEquals(dismissed, preferences.state.value)
    }

    @Test
    fun commonColumnChoicesApplyToMixedListsAndAllowLaterOverrides() {
        val initial = preferences.state.value
        val mixed = SettingsChanges.apply(initial, SettingsEvent.Columns(SearchSource.CONTACTS, 1))
        assertNull(mixed.resultColumns.commonCount)
        assertFalse(mixed.canSuggestSingleColumn(SearchSource.CONTACTS))
        assertTrue(mixed.canSuggestSingleColumn(SearchSource.FILES))
        val single = SettingsChanges.apply(mixed, SettingsEvent.AllColumns(1))
        assertEquals(1, single.resultColumns.commonCount)
        assertFalse(SearchSource.entries.any(single::canSuggestSingleColumn))
        val override = SettingsChanges.apply(single, SettingsEvent.Columns(SearchSource.SMS, 2))
        assertEquals(ResultColumns(1, 1, 1, 1, 2), override.resultColumns)
        assertNull(override.resultColumns.commonCount)
        assertEquals(listOf(SearchSource.SMS), SearchSource.entries.filter(override::canSuggestSingleColumn))
        assertEquals(initial, SettingsChanges.apply(override, SettingsEvent.AllColumns(2)))
    }

    @Test
    fun typingPublishesReadyResultsDuringContinuousInputAndRestoresTheEditor() = runTest {
        val saved = SavedStateHandle()
        val model = model(savedState = saved, initialQuery = "old")
        val previous = model.uiState.value
        val oldResult = previous.results.sections
            .getValue(SearchSource.APPS)
            .single()
        val text = "abcdefghijklmno"

        for (length in 1..text.length) {
            val query = text.take(length)
            model.editQuery(query)
            assertEquals(query, model.editorInput.value.text)
            assertEquals(query, saved.get<String>("query"))
            assertNull(model.resultForKeyboardSelection(previous, oldResult))
            runCurrent()
            assertEquals(query, model.uiState.value.input.text)
            assertEquals(
                query,
                model.uiState.value.results.sections
                    .getValue(SearchSource.APPS)
                    .single()
                    .title,
            )
            if (length < text.length) {
                advanceTimeBy(100)
                runCurrent()
                assertEquals(
                    query,
                    model.uiState.value.results.sections
                        .getValue(SearchSource.APPS)
                        .single()
                        .title,
                )
            }
        }

        model.viewModelScope.cancel()
        val restored = model(savedState = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        assertEquals(text, restored.editorInput.value.text)
        assertEquals(
            text,
            restored.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
    }

    @Test
    fun editingAnEmptySearchImmediatelyInvalidatesThePreviousNotice() = runTest {
        val gate = CompletableDeferred<Unit>()
        val provider = object : SearchProvider {
            override val source = SearchSource.APPS

            override fun search(request: SearchRequest) = flow<List<SearchResult>> {
                if (request.query == "xxx") gate.await()
                emit(emptyList())
                awaitCancellation()
            }
        }
        device.state.value = device.state.value.copy(status = SourceStatus(appsLoading = false))
        val model = model(providers = setOf(provider), initialQuery = "apps: xx")
        assertEquals(R.string.search_no_matches, model.uiState.value.sections.emptyMessage)
        model.editQuery("apps: xxx")
        assertEquals(R.string.search_in_progress, model.uiState.value.sections.emptyMessage)
        runCurrent()
        assertEquals(R.string.search_in_progress, model.uiState.value.sections.emptyMessage)
        gate.complete(Unit)
        runCurrent()
        assertEquals(R.string.search_no_matches, model.uiState.value.sections.emptyMessage)
    }

    @Test
    fun editorUpdatesWhileThePreviousResultsRemainVisibleUntilTheNewResultsArrive() = runTest {
        val gate = CompletableDeferred<Unit>()
        val model = model(initialQuery = "old")
        val displayed = model.uiState.value
        val oldResult = displayed.results.sections
            .getValue(SearchSource.APPS)
            .single()
        beforeResults = { request -> if (request.query == "new") gate.await() }

        model.editQuery("new")
        runCurrent()
        assertEquals("new", model.editorInput.value.text)
        assertEquals("old", model.uiState.value.input.text)
        assertEquals(
            oldResult,
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single(),
        )
        assertTrue(model.uiState.value.sections.showLoading)
        assertNull(model.resultForKeyboardSelection(displayed, oldResult))

        gate.complete(Unit)
        runCurrent()
        assertEquals("new", model.uiState.value.input.text)
        assertEquals(
            "new",
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
    }

    @Test
    fun lateResultsCannotOverwriteTheEditorAndClearingCancelsThePendingPublication() = runTest {
        val gate = CompletableDeferred<Unit>()
        beforeResults = { request -> if (request.query == "old") gate.await() }
        val model = model(initialQuery = "old")
        model.editQuery("older")
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("older", model.editorInput.value.text)
        assertEquals(
            "older",
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )

        model.editQuery("")
        runCurrent()
        assertEquals("", model.editorInput.value.text)
        assertEquals("", model.uiState.value.input.text)
        assertEquals(
            "",
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
        advanceTimeBy(200)
        runCurrent()
        assertEquals("", model.editorInput.value.text)
        assertEquals("", model.uiState.value.input.text)
    }

    @Test
    fun returningToTheDisplayedQueryRejectsTheOldKeyboardSelection() = runTest {
        val gate = CompletableDeferred<Unit>()
        beforeResults = { request -> if (request.query == "cats") gate.await() }
        val model = model(initialQuery = "cat")
        val displayed = model.uiState.value
        val result = displayed.results.sections
            .getValue(SearchSource.APPS)
            .single()
        model.editQuery("cats")
        runCurrent()
        model.editQuery("cat")
        assertNull(model.resultForKeyboardSelection(displayed, result))
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("cat", model.editorInput.value.text)
        advanceTimeBy(200)
        runCurrent()
        assertEquals("cat", model.editorInput.value.text)
        assertEquals("cat", model.uiState.value.input.text)
        assertEquals(
            "cat",
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
        val current = model.uiState.value
        val currentResult = current.results.sections
            .getValue(SearchSource.APPS)
            .single()
        assertNull(model.resultForKeyboardSelection(displayed, result))
        assertEquals(currentResult, model.resultForKeyboardSelection(current, currentResult))
    }

    @Test
    fun currentQueryPublishesFastResultsWhileAnotherSourceIsPending() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val web = object : SearchProvider {
            override val source = SearchSource.WEB

            override fun search(request: SearchRequest) = flow {
                if (request.query == "cats") {
                    started.complete(Unit)
                    gate.await()
                }
                emit(listOf(SearchResult("web", request.query, "", source, 1, ResultAction.Copy(request.query))))
            }
        }
        val model = model(providers = setOf(apps, web), initialQuery = "cat")
        model.editQuery("cats")
        runCurrent()
        assertTrue(started.isCompleted)
        val partial = model.uiState.value
        assertEquals("cats", partial.input.text)
        assertTrue(partial.hasCurrentResults(SearchSource.APPS))
        assertFalse(partial.hasCurrentResults(SearchSource.WEB))
        assertEquals(
            "cats",
            partial.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )

        gate.complete(Unit)
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.WEB))
        assertEquals(
            "cats",
            model.uiState.value.results.sections
                .getValue(SearchSource.WEB)
                .single()
                .title,
        )
    }

    @Test
    fun readyWebResultsKeepTheLastDisplayedAppsWhileTheLatestAppsLoad() = runTest {
        val latestApps = CompletableDeferred<Unit>()
        beforeResults = { request -> if (request.query == "search") latestApps.await() }
        val web = object : SearchProvider {
            override val source = SearchSource.WEB

            override fun search(request: SearchRequest) = flowOf(
                listOf(SearchResult("web", request.query, "", source, 1, ResultAction.Copy(request.query))),
            )
        }
        val model = model(providers = setOf(apps, web), initialQuery = "old")
        for (query in listOf("sea", "sear", "search")) {
            model.editQuery(query)
            runCurrent()
            assertEquals(query, model.uiState.value.input.text)
            assertEquals(
                query,
                model.uiState.value.results.sections
                    .getValue(SearchSource.WEB)
                    .single()
                    .title,
            )
            advanceTimeBy(50)
        }
        assertEquals(4, searches)
        runCurrent()

        val partial = model.uiState.value
        assertEquals("search", partial.input.text)
        assertEquals(
            "sear",
            partial.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
        assertEquals(
            "search",
            partial.results.sections
                .getValue(SearchSource.WEB)
                .single()
                .title,
        )
        assertFalse(partial.hasCurrentResults(SearchSource.APPS))
        assertTrue(partial.hasCurrentResults(SearchSource.WEB))

        latestApps.complete(Unit)
        runCurrent()
        val current = model.uiState.value
        assertTrue(current.hasCurrentResults(SearchSource.APPS))
        assertEquals(
            "search",
            current.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
    }

    @Test
    fun aLeadingDigitShowsCalculatorControlsImmediatelyWithoutTheConverter() = runTest {
        preferences.update { it.copy(enabled = setOf(SearchSource.APPS, SearchSource.CALCULATOR)) }
        val model = model(initialQuery = "old")

        model.editQuery("2")

        assertEquals("2", model.editorInput.value.text)
        assertEquals("2", model.uiState.value.input.text)
        assertTrue(model.uiState.value.calculation.showControls)
    }

    @Test
    fun typingAnAppNameWithAnEmbeddedDigitPublishesReadyResults() = runTest {
        val model = model(initialQuery = "mp")

        model.editQuery("mp3")
        runCurrent()
        advanceTimeBy(100)
        model.editQuery("mp3 player")
        runCurrent()

        assertEquals("mp3 player", model.editorInput.value.text)
        assertEquals("mp3 player", model.uiState.value.input.text)
        assertEquals(
            "mp3 player",
            model.uiState.value.results.sections
                .getValue(SearchSource.APPS)
                .single()
                .title,
        )
    }

    @Test
    fun disablingCalculatorReleasesDraftFocusAndKeepsTheDraft() = runTest {
        val handle = SavedStateHandle()
        val model = model(savedState = handle, initialQuery = "2+3")
        val draft = requireNotNull(model.addDraft())
        model.editDraft(draft, "7+8")
        assertEquals(draft, model.uiState.value.calculation.drafts.focusedId)

        preferences.update { it.copy(enabled = it.enabled - SearchSource.CALCULATOR) }
        runCurrent()
        assertFalse(model.uiState.value.calculation.workspaceVisible)
        assertNull(model.uiState.value.calculation.drafts.focusedId)
        assertEquals("2+3", model.uiState.value.input.text)

        preferences.update { it.copy(enabled = it.enabled + SearchSource.CALCULATOR) }
        runCurrent()
        assertTrue(model.uiState.value.calculation.workspaceVisible)
        assertNull(model.uiState.value.calculation.drafts.focusedId)
        model.viewModelScope.cancel()
        val restored = model(savedState = handle, initialQuery = "2+3").uiState.value.calculation
        assertNull(restored.drafts.focusedId)
        assertEquals(
            "7+8",
            restored.drafts.drafts
                .single()
                .text,
        )
    }

    @Test
    fun changingTheLaunchClearsTheRestoredDraftAndSectionExpansion() = runTest {
        val appResults = List(20) { index ->
            SearchResult("app:$index", "App $index", "", SearchSource.APPS, 1, ResultAction.Copy("App $index"))
        }
        val provider = object : SearchProvider {
            override val source = SearchSource.APPS

            override fun search(request: SearchRequest) = flowOf(appResults)
        }

        fun SearchViewModel.visibleAppCount() = uiState.value.sections.sections
            .single { it.source == provider.source }
            .items.size

        val handle = SavedStateHandle()
        val original = model(savedState = handle, providers = setOf(provider), initialQuery = "2 + 3", launchId = 40)
        val preview = original.visibleAppCount()
        original.expandSection(provider.source)
        val expandedCount = original.visibleAppCount()
        assertTrue(expandedCount > preview)

        original.toggleNumericKeyboard()
        val draft = requireNotNull(original.addDraft())
        original.editDraft(draft, " 7 + 8")
        runCurrent()
        assertEquals(
            "7 + 8",
            original.uiState.value.calculation.drafts.drafts
                .single()
                .text,
        )
        assertTrue(
            original.uiState.value.calculation.drafts.drafts
                .single()
                .assessment
                ?.results
                ?.isNotEmpty() == true,
        )

        val saved = handle.keys().associateWith { handle.get<Any?>(it) }
        original.viewModelScope.cancel()
        val restored = model(savedState = SavedStateHandle(saved), providers = setOf(provider), launchId = 40)
        assertEquals("2 + 3", restored.uiState.value.input.text)
        assertEquals(expandedCount, restored.visibleAppCount())
        assertEquals(
            "7 + 8",
            restored.uiState.value.calculation.drafts.drafts
                .single()
                .text,
        )
        assertEquals(draft, restored.uiState.value.calculation.drafts.focusedId)

        val next = model(savedState = SavedStateHandle(saved), providers = setOf(provider), initialQuery = "2 + 3", launchId = 41)
        assertEquals(preview, next.visibleAppCount())
        assertTrue(
            next.uiState.value.calculation.drafts.drafts
                .isEmpty(),
        )
        assertFalse(next.uiState.value.calculation.numericKeyboard)
    }

    @Test
    fun changingTheQueryKeepsPreviousResultsVisibleUntilTheReplacementIsReady() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("old"))
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        beforeResults = { gate.await() }
        model.onEvent(SearchEvent.QueryChanged("new"))
        assertEquals(
            "new",
            model.uiState.value.input.text,
        )
        assertEquals(
            "old",
            model.uiState.value.results.query,
        )
        assertFalse(model.uiState.value.resultsCurrent)
        assertEquals(
            "old",
            model.uiState.value.results.sections[SearchSource.APPS]
                ?.single()
                ?.title,
        )
        gate.complete(Unit)
        runCurrent()
        assertTrue(model.uiState.value.resultsCurrent)
        assertEquals(
            "new",
            model.uiState.value.results.sections[SearchSource.APPS]!!
                .single()
                .title,
        )
    }

    @Test
    fun aVisibleResultUsesTheDisplayedActionWhileKeyboardSubmissionWaitsForTheNewQuery() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("old"))
        runCurrent()
        val previous = model.uiState.value
        val oldResult = previous.results.sections
            .getValue(SearchSource.APPS)
            .single()
        assertEquals(ResultAction.Copy("old"), model.resultForKeyboardSelection(previous, oldResult)?.action)

        model.onEvent(SearchEvent.QueryChanged("new"))
        val pending = model.uiState.value
        assertNull(model.resultForKeyboardSelection(previous, oldResult))
        assertEquals(ResultAction.Copy("old"), model.actionForSelection(SearchResultSelection(oldResult)))
        runCurrent()

        val current = model.uiState.value
        val newResult = current.results.sections
            .getValue(SearchSource.APPS)
            .single()
        assertEquals(oldResult.id, newResult.id)
        assertNull(model.resultForKeyboardSelection(previous, oldResult))
        assertNull(model.resultForKeyboardSelection(pending, oldResult))
        assertEquals(ResultAction.Copy("old"), model.actionForSelection(SearchResultSelection(oldResult)))
        assertEquals(ResultAction.Copy("new"), model.resultForKeyboardSelection(current, newResult)?.action)
    }

    @Test
    fun enterUsesTheAccessibleFilesEvenWhenTheProviderStillReturnsARevokedFolder() = runTest {
        val root = "content://test/tree/revoked"
        val otherRoot = "content://test/tree/available"
        val file = SearchResult(
            id = "report",
            title = "Report",
            subtitle = "",
            source = SearchSource.FILES,
            score = 1,
            action = ResultAction.OpenDocument("content://test/report", "text/plain", root),
            details = SearchResultDetails.File(FileCategory.Document, SearchResultDetails.FileExcerpt("Report excerpt", "report")),
        )
        val other = file.copy(id = "other", action = ResultAction.OpenDocument("content://test/other", "text/plain", otherRoot))
        val provider = object : SearchProvider {
            override val source = SearchSource.FILES

            override fun search(request: SearchRequest) = flowOf(listOf(file, other))
        }
        preferences.update { it.copy(enabled = setOf(SearchSource.FILES), folders = listOf(root, otherRoot)) }
        device.state.value = device.state.value.copy(permissions = DevicePermissions(readableFolders = setOf(root, otherRoot)))
        val model = model(providers = setOf(provider), initialQuery = "report")
        val displayed = model.uiState.value
        assertEquals(file, model.resultForKeyboardSelection(displayed, file))

        device.state.value = device.state.value.copy(permissions = DevicePermissions(readableFolders = setOf(otherRoot)))
        runCurrent()
        val latest = model.uiState.value
        assertEquals(listOf(file, other), latest.results.sections[SearchSource.FILES])
        assertNull(model.resultForKeyboardSelection(displayed, file))
        assertEquals(other, model.resultForKeyboardSelection(latest, other))
        assertEquals(file.action, model.actionForSelection(SearchResultSelection(file)))
        assertEquals(ResultAction.Copy("content://test/report"), model.actionForSelection(SearchResultSelection(file, ResultChoice.CopyFileLocation)))
        assertEquals(ResultAction.Copy("Report excerpt"), model.actionForSelection(SearchResultSelection(file, ResultChoice.CopyFileExcerpt)))
    }

    @Test
    fun conversionActionsUseAnExplicitQueryWithoutUpdatingPreferences() = runTest {
        val model = model(initialQuery = "calc: 200 USD in EUR")
        val request = CurrencyConverter.Request("200", "USD", "EUR", "USD to EUR")
        val conversion = SearchResult(
            id = "currency",
            title = "Currency",
            subtitle = "",
            source = SearchSource.CONVERTER,
            score = 1,
            action = ResultAction.Copy("160 EUR"),
            details = SearchResultDetails.Currency(request, quick = false, resolution = CurrencyResolution.Ready("160")),
        )
        val pickGbp = ConversionAction.ChooseUnit(ConversionSide.TO, "GBP")
        assertEquals("calc: 200 USD in GBP", model.changeConversion(conversion, pickGbp))
        assertEquals("calc: 160 EUR in USD", model.changeConversion(conversion, ConversionAction.Swap))
        assertEquals("calc: 160 EUR in USD", model.changeConversion(conversion, ConversionAction.ChooseUnit(ConversionSide.TO, "USD")))
        assertNull(model.changeConversion(conversion, ConversionAction.ChooseUnit(ConversionSide.TO, "EUR")))
        assertNull(model.changeConversion(conversion, ConversionAction.ChooseUnit(ConversionSide.TO, "INVALID")))
        listOf("160.12345" to "160.12", "0.0000012345" to "0.0000012").forEach { (precise, displayed) ->
            val fractional = conversion.copy(details = SearchResultDetails.Currency(request, quick = false, resolution = CurrencyResolution.Ready(precise)))
            assertEquals("calc: $displayed EUR in USD", model.changeConversion(fractional, ConversionAction.Swap))
            assertEquals("calc: $displayed EUR in USD", model.changeConversion(fractional, ConversionAction.ChooseUnit(ConversionSide.TO, "USD")))
        }
        val loading = conversion.copy(details = SearchResultDetails.Currency(request, quick = true, resolution = CurrencyResolution.Loading))
        assertEquals("calc: 200 EUR in USD", model.changeConversion(loading, ConversionAction.Swap))
        assertEquals("calc: 200 USD in GBP", model.changeConversion(loading, pickGbp))
        assertEquals(CurrencyPair(), preferences.state.value.quickCurrencyPair)
        assertEquals("calc: 200 USD in EUR", model.uiState.value.input.text)
    }

    @Test
    fun quickConversionUsesTheSavedPairAgainAfterEditingTheCurrentConversion() = runTest {
        val initial = preferences.state.value
        val provider = object : SearchProvider {
            override val source = SearchSource.CONVERTER

            override fun search(request: SearchRequest) = preferences.state.map { current ->
                val quick = CurrencyConverter.quickRequest(request.query, current.quickCurrencyPair)
                val conversion = quick ?: CurrencyConverter.requests(request.query, current.quickCurrencyPair).single()
                listOf(
                    SearchResult(
                        id = "currency",
                        title = "Currency",
                        subtitle = "",
                        source = source,
                        score = 1,
                        action = ResultAction.Copy("0.125 EUR"),
                        details = SearchResultDetails.Currency(
                            conversion,
                            quick = quick != null,
                            resolution = CurrencyResolution.Ready("0.125"),
                        ),
                    ),
                )
            }
        }

        fun SearchViewModel.currentConversion() = uiState.value.results.sections
            .getValue(provider.source)
            .single()

        val model = model(providers = setOf(provider), initialQuery = "20")
        val quick = model.currentConversion()
        val edited = model.changeConversion(quick, ConversionAction.ChooseUnit(ConversionSide.TO, "GBP"))!!
        assertEquals("20 RUB in GBP", edited)
        model.editQuery(edited)
        runCurrent()
        assertEquals(
            "GBP",
            model
                .currentConversion()
                .conversion
                ?.to
                ?.unit,
        )
        assertEquals(initial, preferences.state.value)

        val swap = model.changeConversion(model.currentConversion(), ConversionAction.Swap)
        assertEquals("0.13", CurrencyConverter.requests(swap!!).single().amount)
        model.editQuery("20")
        runCurrent()
        assertEquals(
            initial.quickCurrencyPair.to.name,
            model
                .currentConversion()
                .conversion
                ?.to
                ?.unit,
        )

        preferences.update { SettingsChanges.apply(it, SettingsEvent.QuickCurrencyPair(CurrencyPair(QuickCurrency.EUR, QuickCurrency.JPY))) }
        runCurrent()
        val reopened = model(providers = setOf(provider), initialQuery = "20", launchId = 1)
        assertEquals(
            "EUR",
            reopened
                .currentConversion()
                .conversion
                ?.from
                ?.unit,
        )
        assertEquals(
            "JPY",
            reopened
                .currentConversion()
                .conversion
                ?.to
                ?.unit,
        )
        assertEquals(initial.suggestedCurrencies, preferences.state.value.suggestedCurrencies)
    }

    @Test
    fun conversionCopiesTheAmountShownOnTheSelectedSide() = runTest {
        val resolution = MutableStateFlow<CurrencyResolution>(CurrencyResolution.Loading)
        val currency = object : SearchProvider {
            override val source = SearchSource.CONVERTER

            override fun search(request: SearchRequest) = resolution.map { state ->
                listOf(
                    SearchResult(
                        id = "currency",
                        title = "Currency",
                        subtitle = "",
                        source = source,
                        score = 1,
                        action = if (state is CurrencyResolution.Ready) {
                            ResultAction.Copy("${state.amount} EUR", ConversionSide.TO)
                        } else {
                            ResultAction.OpenUrl("https://example.com/rates")
                        },
                        details = SearchResultDetails.Currency(
                            request = CurrencyConverter.Request("20", "USD", "EUR", "USD to EUR"),
                            quick = false,
                            resolution = state,
                        ),
                    ),
                )
            }
        }
        val model = model(providers = setOf(currency), initialQuery = "20 USD to EUR")

        fun currentResult() = model.uiState.value.results.sections
            .getValue(currency.source)
            .single()

        fun copy(
            result: SearchResult,
            side: ConversionSide,
        ) = model.actionForSelection(SearchResultSelection(result, ResultChoice.CopyConversion(side)))

        assertEquals(ResultAction.Copy("20 USD", ConversionSide.FROM), copy(currentResult(), ConversionSide.FROM))
        assertNull(copy(currentResult(), ConversionSide.TO))

        resolution.value = CurrencyResolution.Ready("18.12654321")
        runCurrent()
        val displayed = currentResult()
        val defaultAction = model.resultForKeyboardSelection(model.uiState.value, displayed)?.let { model.actionForSelection(SearchResultSelection(it)) }
        assertEquals(ResultAction.Copy("18.13 EUR", ConversionSide.TO), defaultAction)
        assertEquals(defaultAction, copy(displayed, ConversionSide.TO))

        resolution.value = CurrencyResolution.Ready("17.12345")
        runCurrent()
        assertEquals(ResultAction.Copy("18.13 EUR", ConversionSide.TO), copy(displayed, ConversionSide.TO))
        assertEquals(ResultAction.Copy("17.12 EUR", ConversionSide.TO), copy(currentResult(), ConversionSide.TO))

        resolution.value = CurrencyResolution.Unavailable(CurrencyResolution.Unavailable.Reason.DOWNLOAD_FAILED)
        runCurrent()
        assertNull(copy(currentResult(), ConversionSide.TO))
        assertEquals(ResultAction.Copy("20 USD", ConversionSide.FROM), copy(currentResult(), ConversionSide.FROM))
    }

    @Test
    fun fasterSourcesDoNotTemporarilyRemoveAppResults() = runTest {
        val web = object : SearchProvider {
            override val source = SearchSource.WEB

            override fun search(request: SearchRequest) = flowOf(
                listOf(
                    SearchResult(
                        "web",
                        request.query,
                        "",
                        source,
                        1,
                        ResultAction.Copy(request.query),
                    ),
                ),
            )
        }
        val model = model(providers = setOf(apps, web))
        model.onEvent(SearchEvent.QueryChanged("old"))
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        beforeResults = { gate.await() }
        model.onEvent(SearchEvent.QueryChanged("new"))
        runCurrent()
        assertEquals(
            "old",
            model.uiState.value.results.sections[SearchSource.APPS]
                ?.single()
                ?.title,
        )
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.WEB))
        gate.complete(Unit)
        runCurrent()
        assertEquals(
            "new",
            model.uiState.value.results.sections[SearchSource.APPS]
                ?.single()
                ?.title,
        )
        assertEquals(
            "new",
            model.uiState.value.results.sections[SearchSource.WEB]
                ?.single()
                ?.title,
        )
    }

    @Test
    fun slowerSourcesStayVisibleUntilTheyHaveAResultForTheNewQuery() = runTest {
        val nextWeb = CompletableDeferred<Unit>()
        val web = object : SearchProvider {
            override val source = SearchSource.WEB

            override fun search(request: SearchRequest) = flow {
                if (request.query == "new") nextWeb.await()
                emit(
                    if (request.query == "new") {
                        emptyList()
                    } else {
                        listOf(
                            SearchResult(
                                "web",
                                request.query,
                                "",
                                source,
                                1,
                                ResultAction.Copy(request.query),
                            ),
                        )
                    },
                )
            }
        }
        val model = model(providers = setOf(apps, web))
        model.onEvent(SearchEvent.QueryChanged("old"))
        runCurrent()
        model.onEvent(SearchEvent.QueryChanged("new"))
        runCurrent()
        val partial = model.uiState.value
        assertEquals(
            "new",
            partial.results.sections[SearchSource.APPS]
                ?.single()
                ?.title,
        )
        assertEquals(
            "old",
            partial.results.sections[SearchSource.WEB]
                ?.single()
                ?.title,
        )
        assertTrue(partial.hasCurrentResults(SearchSource.APPS))
        assertFalse(partial.hasCurrentResults(SearchSource.WEB))
        nextWeb.complete(Unit)
        runCurrent()
        assertTrue(
            model.uiState.value.results.sections[SearchSource.WEB]
                .orEmpty()
                .isEmpty(),
        )
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.WEB))
    }

    @Test
    fun resubscribingShowsTheLastResultsWhileRankingRestarts() = runTest {
        val model = model(collectImmediately = false)
        val first = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.uiState.collect()
        }
        model.onEvent(SearchEvent.QueryChanged("camera"))
        runCurrent()
        first.cancel()
        advanceTimeBy(5001)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        beforeResults = { gate.await() }
        val seen = mutableListOf<String?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.uiState.collect {
                seen += it.results.sections[SearchSource.APPS]
                    ?.single()
                    ?.title
            }
        }
        runCurrent()
        assertEquals(listOf("camera"), seen)
        gate.complete(Unit)
        runCurrent()
        assertTrue(seen.all { it == "camera" })
    }

    @Test
    fun changingTheSourceRemovesResultsFromThePreviousSelection() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("camera"))
        runCurrent()
        model.onEvent(SearchEvent.QueryChanged("calc: camera"))
        assertFalse(SearchSource.APPS in model.uiState.value.results.sections)
        runCurrent()
        assertEquals(
            SearchSource.CALCULATOR,
            model.uiState.value.results.sourceFilter,
        )
        assertFalse(
            model.uiState.value.results.sections
                .containsKey(SearchSource.APPS),
        )
    }

    @Test
    fun switchingBetweenAllAndCalendarKeepsTheAgendaThroughPendingResults() = runTest {
        var nextAgenda = CompletableDeferred<List<SearchResult>>()
        val upcoming = SearchResult(
            id = "calendar:1",
            title = "Upcoming event",
            subtitle = "",
            source = SearchSource.CALENDAR,
            score = 1,
            action = ResultAction.Copy("Upcoming event"),
        )
        nextAgenda.complete(listOf(upcoming))
        val calendar = object : SearchProvider {
            override val source = SearchSource.CALENDAR

            override fun search(request: SearchRequest) = flow { emit(nextAgenda.await()) }
        }
        device.state.value = device.state.value.copy(permissions = DevicePermissions(calendar = true))
        val model = model(providers = setOf(apps, calendar))
        assertEquals(
            listOf(upcoming),
            model.uiState.value.results.sections[SearchSource.CALENDAR],
        )

        nextAgenda = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged("calendar:"))
        runCurrent()
        val filtered = model.uiState.value
        assertEquals(SearchSource.CALENDAR, filtered.results.sourceFilter)
        assertEquals(
            mapOf(SearchSource.CALENDAR to listOf(upcoming)),
            filtered.results.sections,
        )
        assertFalse(filtered.hasCurrentResults(SearchSource.CALENDAR))
        nextAgenda.complete(listOf(upcoming))
        runCurrent()

        val nextApps = CompletableDeferred<Unit>()
        beforeResults = { nextApps.await() }
        nextAgenda = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged(""))
        runCurrent()
        val loadingHome = model.uiState.value
        assertFalse(loadingHome.hasCurrentResults(SearchSource.APPS))
        assertEquals(
            listOf(upcoming),
            loadingHome.sections.sections
                .single { it.source == SearchSource.CALENDAR }
                .items
                .map { it.result },
        )
        nextApps.complete(Unit)
        runCurrent()
        val partial = model.uiState.value
        assertNull(partial.results.sourceFilter)
        assertTrue(partial.hasCurrentResults(SearchSource.APPS))
        assertFalse(partial.hasCurrentResults(SearchSource.CALENDAR))
        assertEquals(listOf(upcoming), partial.results.sections[SearchSource.CALENDAR])
        nextAgenda.complete(emptyList())
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertTrue(
            model.uiState.value.results.sections[SearchSource.CALENDAR]
                .orEmpty()
                .isEmpty(),
        )
    }

    @Test
    fun appTilesRemainVisibleAcrossHomeAndSearchUntilTheNewRankingIsReady() = runTest {
        val messages = SearchResult("org.example.messages/.MainActivity", "Messages", "", SearchSource.APPS, 1, ResultAction.Copy("messages"))
        val camera = SearchResult("org.example.camera/.MainActivity", "Camera", "", SearchSource.APPS, 1, ResultAction.Copy("camera"))
        val home = listOf(messages, camera)
        val match = messages.copy(score = 10)
        var nextApps = CompletableDeferred(home)
        val apps = object : SearchProvider {
            override val source = SearchSource.APPS

            override fun search(request: SearchRequest) = flow { emit(nextApps.await()) }
        }
        val model = model(providers = setOf(apps))

        fun visibleApps() = model.uiState.value.sections.sections
            .firstOrNull { it.source == SearchSource.APPS }
            ?.items
            .orEmpty()
            .map { it.result }

        assertEquals(home, visibleApps())
        nextApps = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged("m"))
        runCurrent()
        val searching = model.uiState.value
        assertEquals(home, visibleApps())
        assertFalse(searching.hasCurrentResults(SearchSource.APPS))
        assertNull(model.resultForKeyboardSelection(searching, messages))
        assertEquals(camera.action, model.actionForSelection(SearchResultSelection(camera)))

        nextApps.complete(listOf(match))
        runCurrent()
        assertEquals(listOf(match), visibleApps())
        assertEquals(match, model.resultForKeyboardSelection(model.uiState.value, match))

        nextApps = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged(""))
        runCurrent()
        assertEquals(listOf(match), visibleApps())
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        nextApps.complete(home)
        runCurrent()
        assertEquals(home, visibleApps())
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.APPS))
    }

    @Test
    fun pendingSectionsKeepOnlyResultsAllowedForTheTargetQuery() = runTest {
        val root = "content://test/tree/documents"
        val home = SearchResult("app_setting:main", "Global Search settings", "", SearchSource.SETTINGS, 0, OpenAppSetting(SettingId.MAIN.id))
        val system = SearchResult("setting:display", "Display settings", "", SearchSource.SETTINGS, 20, ResultAction.OpenSystemScreen("android.settings.DISPLAY_SETTINGS"))
        val file = SearchResult("file:settings", "Settings notes", "", SearchSource.FILES, 10, ResultAction.OpenDocument("content://test/settings", "text/plain", root))
        val link = SearchResult("web:search", "Web search", "", SearchSource.WEB, 1, ResultAction.OpenUrl("https://example.test/?q=settings"))
        val providers = setOf(SearchSource.SETTINGS, SearchSource.FILES, SearchSource.WEB)
        val responses = mutableMapOf(
            SearchSource.SETTINGS to CompletableDeferred(listOf(home)),
            SearchSource.FILES to CompletableDeferred(emptyList<SearchResult>()),
            SearchSource.WEB to CompletableDeferred(emptyList<SearchResult>()),
        )
        preferences.update { it.copy(enabled = providers, folders = listOf(root), hideSettingsButton = false) }
        device.state.value = device.state.value.copy(permissions = DevicePermissions(readableFolders = setOf(root)))
        val model = model(
            providers = providers
                .map { candidate ->
                    object : SearchProvider {
                        override val source = candidate

                        override fun search(request: SearchRequest) = flow { emit(responses.getValue(source).await()) }
                    }
                }.toSet(),
        )

        fun visibleResults() = model.uiState.value.sections.sections
            .associate { section -> section.source to section.items.map { it.result } }

        val homeSections = mapOf(SearchSource.SETTINGS to listOf(home))
        assertEquals(homeSections, visibleResults())
        providers.forEach { responses[it] = CompletableDeferred() }
        model.onEvent(SearchEvent.QueryChanged("settings"))
        assertEquals(homeSections, visibleResults())
        responses.getValue(SearchSource.FILES).complete(listOf(file))
        responses.getValue(SearchSource.WEB).complete(listOf(link))
        runCurrent()
        assertEquals(homeSections + mapOf(SearchSource.FILES to listOf(file), SearchSource.WEB to listOf(link)), visibleResults())
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.SETTINGS))
        assertNull(model.resultForKeyboardSelection(model.uiState.value, home))
        assertEquals(home.action, model.actionForSelection(SearchResultSelection(home)))

        val matchedHome = home.copy(score = 10)
        val matched = mapOf(SearchSource.SETTINGS to listOf(system, matchedHome), SearchSource.FILES to listOf(file), SearchSource.WEB to listOf(link))
        responses.getValue(SearchSource.SETTINGS).complete(matched.getValue(SearchSource.SETTINGS))
        runCurrent()
        assertEquals(matched, visibleResults())

        providers.forEach { responses[it] = CompletableDeferred() }
        model.onEvent(SearchEvent.QueryChanged("setting"))
        runCurrent()
        assertEquals(matched, visibleResults())
        device.state.value = device.state.value.copy(permissions = DevicePermissions())
        runCurrent()
        assertTrue(visibleResults()[SearchSource.FILES].isNullOrEmpty())
        device.state.value = device.state.value.copy(permissions = DevicePermissions(readableFolders = setOf(root)))
        runCurrent()
        assertEquals(matched, visibleResults())

        providers.forEach { responses[it] = CompletableDeferred() }
        model.onEvent(SearchEvent.QueryChanged(""))
        assertEquals(mapOf(SearchSource.SETTINGS to listOf(matchedHome)), visibleResults())
        assertNull(model.resultForKeyboardSelection(model.uiState.value, matchedHome))
        responses.getValue(SearchSource.FILES).complete(emptyList())
        responses.getValue(SearchSource.WEB).complete(emptyList())
        responses.getValue(SearchSource.SETTINGS).complete(listOf(home))
        runCurrent()
        assertEquals(homeSections, visibleResults())
    }

    @Test
    fun editingAndClearingTheQueryKeepsCalendarCardsUntilCalendarResponds() = runTest {
        val event = CalendarResultDetails(
            start = 1_767_268_800_000L,
            end = 1_767_272_400_000L,
            allDay = false,
            calendarName = "Work",
            account = "",
            color = 0,
            location = "",
        )
        val upcoming = SearchResult(
            id = "calendar:1:${event.start}",
            title = "Upcoming event",
            subtitle = event.calendarName,
            source = SearchSource.CALENDAR,
            score = 1,
            action = ResultAction.OpenCalendarEvent(id = 1, start = event.start, end = event.end),
            details = SearchResultDetails.Calendar(event),
        )
        var nextCalendar = CompletableDeferred(listOf(upcoming))
        var calendarResponded = false
        val calendar = object : SearchProvider {
            override val source = SearchSource.CALENDAR

            override fun search(request: SearchRequest) = flow {
                emit(nextCalendar.await())
                calendarResponded = true
            }
        }
        preferences.update { it.copy(enabled = setOf(SearchSource.APPS, SearchSource.CALENDAR)) }
        device.state.value = device.state.value.copy(permissions = DevicePermissions(calendar = true))
        val initialApps = CompletableDeferred<Unit>()
        beforeResults = { initialApps.await() }
        val model = model(providers = setOf(apps, calendar))

        fun calendarSection() = model.uiState.value.sections.sections
            .firstOrNull { it.source == SearchSource.CALENDAR }

        assertTrue(calendarResponded)
        assertFalse(model.uiState.value.displayReady)
        assertNull(calendarSection())
        initialApps.complete(Unit)
        runCurrent()

        val agendaCard = requireNotNull(calendarSection()).items.single()
        assertTrue(agendaCard.card is SearchResultCard.Calendar)
        assertEquals(upcoming, model.resultForKeyboardSelection(model.uiState.value, agendaCard.result))

        nextCalendar = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged("upcoming"))
        assertEquals(agendaCard, calendarSection()?.items?.single())
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertEquals(agendaCard, calendarSection()?.items?.single())
        assertNull(model.resultForKeyboardSelection(model.uiState.value, agendaCard.result))
        assertEquals(upcoming.action, model.actionForSelection(SearchResultSelection(agendaCard.result)))

        val match = upcoming.copy(score = 10)
        nextCalendar.complete(listOf(match))
        runCurrent()
        val matchedCard = requireNotNull(calendarSection()).items.single()
        assertEquals(agendaCard.result.id, matchedCard.result.id)
        assertEquals(agendaCard.card, matchedCard.card)
        assertEquals(match, model.resultForKeyboardSelection(model.uiState.value, matchedCard.result))

        nextCalendar = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged(""))
        assertEquals(matchedCard, calendarSection()?.items?.single())
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertEquals(matchedCard, calendarSection()?.items?.single())
        assertNull(model.resultForKeyboardSelection(model.uiState.value, matchedCard.result))
        assertEquals(upcoming.action, model.actionForSelection(SearchResultSelection(matchedCard.result)))

        nextCalendar.complete(emptyList())
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertNull(calendarSection())

        nextCalendar = CompletableDeferred(listOf(match))
        model.onEvent(SearchEvent.QueryChanged("upcoming"))
        runCurrent()
        assertEquals(matchedCard, calendarSection()?.items?.single())

        val nextApps = CompletableDeferred<Unit>()
        beforeResults = { nextApps.await() }
        nextCalendar = CompletableDeferred(listOf(upcoming))
        calendarResponded = false
        model.onEvent(SearchEvent.QueryChanged(""))
        runCurrent()
        assertTrue(calendarResponded)
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        assertEquals(matchedCard, calendarSection()?.items?.single())
        nextApps.complete(Unit)
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertEquals(agendaCard, calendarSection()?.items?.single())

        preferences.update { it.copy(calendarWidgetEnabled = false) }
        runCurrent()
        assertNull(calendarSection())
        nextCalendar = CompletableDeferred(listOf(match))
        model.onEvent(SearchEvent.QueryChanged("upcoming"))
        runCurrent()
        assertEquals(matchedCard, calendarSection()?.items?.single())
        nextCalendar = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged(""))
        assertNull(calendarSection())
        runCurrent()
        assertFalse(model.uiState.value.hasCurrentResults(SearchSource.CALENDAR))
        assertNull(calendarSection())
        nextCalendar.complete(listOf(upcoming))
        runCurrent()
        assertNull(calendarSection())
    }

    @Test
    fun returningFromAppsToAllKeepsTheAppRowsInPlaceWhileResultsLoad() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("apps:"))
        runCurrent()
        val appRows = model.uiState.value.results.sections
            .getValue(SearchSource.APPS)
        val allReady = CompletableDeferred<Unit>()
        beforeResults = { allReady.await() }

        model.onEvent(SearchEvent.QueryChanged(""))
        runCurrent()

        val loading = model.uiState.value
        assertNull(loading.results.sourceFilter)
        assertEquals(appRows, loading.results.sections[SearchSource.APPS])
        assertFalse(loading.hasCurrentResults(SearchSource.APPS))
        allReady.complete(Unit)
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.APPS))
        assertEquals(appRows, model.uiState.value.results.sections[SearchSource.APPS])
    }

    @Test
    fun wideningTheFilterKeepsExistingSettingsWhileTheRemainingSourcesArrive() = runTest {
        val wifi = SearchResult(
            id = "wifi",
            title = "Wi-Fi",
            subtitle = "",
            source = SearchSource.SETTINGS,
            score = 1,
            action = ResultAction.Copy("wifi"),
        )
        var replacement = CompletableDeferred<List<SearchResult>>().apply {
            complete(
                listOf(wifi),
            )
        }
        val settings = object : SearchProvider {
            override val source = SearchSource.SETTINGS

            override fun search(request: SearchRequest) = flow { emit(replacement.await()) }
        }
        val model = model(providers = setOf(apps, settings))
        model.onEvent(SearchEvent.QueryChanged("settings: wifi"))
        runCurrent()
        assertEquals(listOf(wifi), model.uiState.value.results.sections[SearchSource.SETTINGS])

        replacement = CompletableDeferred()
        model.onEvent(SearchEvent.QueryChanged("wifi"))
        runCurrent()
        val partial = model.uiState.value
        assertNull(partial.results.sourceFilter)
        assertTrue(partial.hasCurrentResults(SearchSource.APPS))
        assertFalse(partial.hasCurrentResults(SearchSource.SETTINGS))
        assertEquals(listOf(wifi), partial.results.sections[SearchSource.SETTINGS])

        replacement.complete(emptyList())
        runCurrent()
        assertTrue(model.uiState.value.hasCurrentResults(SearchSource.SETTINGS))
        assertTrue(
            model.uiState.value.results.sections[SearchSource.SETTINGS]
                .orEmpty()
                .isEmpty(),
        )
    }

    @Test
    fun appearanceAndDeviceStatusUpdateTheScreenWithoutRestartingSearch() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("camera"))
        runCurrent()
        val count = searches
        preferences.update { it.copy(palette = ThemePalette.GREEN) }
        device.state.value = device.state.value.copy(
            permissions = DevicePermissions(contacts = true),
            status = SourceStatus(
                appsLoading = false,
                filesError = IndexIssue.Unavailable,
            ),
        )
        runCurrent()
        val state = model.uiState.value
        assertEquals(
            ThemePalette.GREEN,
            state.preferences.palette,
        )
        assertTrue(state.device.permissions.contacts)
        assertEquals(
            IndexIssue.Unavailable,
            state.device.status.filesError,
        )
        assertEquals(
            "camera",
            state.results.sections[SearchSource.APPS]!!
                .single()
                .title,
        )
        assertEquals(
            count,
            searches,
        )
    }

    @Test
    fun sourceSelectionAndDisablingItsSourceRemainConsistentInOneState() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("apps: camera"))
        runCurrent()
        assertEquals(
            SearchSource.APPS,
            model.uiState.value.results.sourceFilter,
        )
        preferences.update { it.copy(enabled = it.enabled - SearchSource.APPS) }
        runCurrent()
        val disabled = model.uiState.value
        assertEquals(SearchSource.APPS, disabled.results.sourceFilter)
        assertTrue(disabled.results.sections.isEmpty())
        assertEquals(SearchAccessAction.Enable, disabled.sources.getValue(SearchSource.APPS).accessAction)
        assertEquals(
            "apps: camera",
            model.uiState.value.input.text,
        )
        preferences.update { it.copy(enabled = it.enabled + SearchSource.APPS) }
        runCurrent()
        assertEquals(SearchSource.APPS, model.uiState.value.results.sourceFilter)
        assertNull(
            model.uiState.value.sources
                .getValue(SearchSource.APPS)
                .accessAction,
        )
    }

    @Test
    fun restoringTheQueryIgnoresAnObsoleteExplicitSourceSelection() = runTest {
        val saved = SavedStateHandle()
        val first = model(saved)
        first.onEvent(SearchEvent.QueryChanged("calc: 2+2"))
        saved["explicitSource"] = true
        runCurrent()
        first.viewModelScope.cancel()
        val restored = model(saved)
        assertEquals(
            "calc: 2+2",
            restored.uiState.value.input.text,
        )
        assertEquals(SearchSource.CALCULATOR, restored.uiState.value.results.sourceFilter)
        assertEquals(
            "2+2",
            restored.uiState.value.results.query,
        )
        restored.viewModelScope.cancel()
        val relaunched = model(saved, initialQuery = "apps: camera", launchId = 1)
        assertEquals("apps: camera", relaunched.uiState.value.input.text)
        assertEquals(
            SearchSource.APPS,
            relaunched.uiState.value.results.sourceFilter,
        )
    }

    @Test
    fun onlyTheCurrentFailureCanBeDismissedAndEditsClearItImmediately() = runTest {
        val model = model(initialQuery = "camera")
        val failure = SearchEvent.MessageShown(SearchMessage.NO_BROWSER)
        model.onEvent(failure)
        val first = model.uiState.value.messageSequence
        model.onEvent(failure)
        val second = model.uiState.value.messageSequence
        assertTrue(second > first)
        model.dismissMessage(first)
        assertEquals(SearchMessage.NO_BROWSER, model.uiState.value.message)
        model.editQuery("cameras")
        assertNull(model.uiState.value.message)
        runCurrent()
        assertNull(model.uiState.value.message)
        model.onEvent(failure)
        model.dismissMessage(second)
        assertEquals(SearchMessage.NO_BROWSER, model.uiState.value.message)
        model.dismissMessage(model.uiState.value.messageSequence)
        assertNull(model.uiState.value.message)
    }

    @Test
    fun onlySuccessfulOpenEventsRecordUsageAndEditingClearsFeedback() = runTest {
        val model = model()
        model.onEvent(SearchEvent.QueryChanged("apps: camera"))
        model.onEvent(SearchEvent.MessageShown(SearchMessage.LAUNCH_FAILED))
        runCurrent()
        assertTrue(preferences.launches.isEmpty())
        assertEquals(
            SearchMessage.LAUNCH_FAILED,
            model.uiState.value.message,
        )
        val result = model.uiState.value.results.sections[SearchSource.APPS]!!
            .single()
        model.onEvent(
            SearchEvent.ResultOpened(
                result = result,
            ),
        )
        runCurrent()
        assertEquals(
            listOf(Triple(result.id, result.source, "apps: camera")),
            preferences.launches,
        )
        assertTrue(
            model.uiState.value.copiedResult
                ?.matches(id = result.id, text = (result.action as ResultAction.Copy).text) == true,
        )
        advanceTimeBy(1501)
        runCurrent()
        assertNull(model.uiState.value.copiedResult)
        model.onEvent(SearchEvent.MessageShown(SearchMessage.LAUNCH_FAILED))
        model.onEvent(SearchEvent.QueryChanged("clock"))
        runCurrent()
        assertNull(model.uiState.value.message)
    }
}
