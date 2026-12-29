package com.simad.global_search

import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.SourceStatus
import com.simad.global_search.data.files.offersSharedStorage
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.feature.search.engine.SearchConfiguration
import com.simad.global_search.feature.search.engine.SearchSession
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.SearchResultOrigin
import com.simad.global_search.feature.search.model.SearchState
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchExpansion
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.presentation.SearchSectionAction
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.collapseSection
import com.simad.global_search.feature.search.presentation.expandSection
import com.simad.global_search.feature.search.presentation.resultForKeyboardSelection
import com.simad.global_search.feature.search.presentation.searchSections
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.sectionLayouts
import org.junit.Assert.*
import org.junit.Test

class SearchSourceStatusTest {
    @Test
    fun disabledCalculatorPrefixOffersToEnableInsteadOfShowingConversions() {
        val search = state(SearchSource.CONVERTER).withResult(SearchSource.CONVERTER).filtered(SearchSource.CALCULATOR)

        val section = search.layout().sections.single()
        assertEquals(SearchSource.CALCULATOR, section.source)
        assertTrue(section.items.isEmpty())
        assertEquals(SearchSectionAction.Access(SearchAccessAction.Enable), section.action)
        assertNull(search.layout().emptyMessage)
    }

    @Test
    fun pendingEditsReplaceEmptyResultsUntilTheCurrentSearchFinishes() {
        val empty = state(SearchSource.APPS).filtered(SearchSource.APPS).copy(input = SearchInput("apps: xx"), displayReady = true).prepareSections()
        val pending = empty.copy(input = SearchInput("apps: xxx"), resultsCurrent = false)
        assertEquals(R.string.search_in_progress, pending.prepareSections().sections.emptyMessage)
        val retained = pending.prepareSections(previous = empty)
        assertEquals(R.string.search_in_progress, retained.sections.emptyMessage)
        assertTrue(retained.sections.showLoading)
        assertEquals(
            R.string.search_no_matches,
            retained
                .copy(resultsCurrent = true)
                .prepareSections(retained)
                .sections.emptyMessage,
        )
        assertNull(
            retained
                .withResult(SearchSource.APPS)
                .prepareSections(retained)
                .sections.emptyMessage,
        )
        assertEquals(
            R.string.search_in_progress,
            pending
                .copy(input = SearchInput("xxx"), results = pending.results.copy(sourceFilter = null))
                .prepareSections(empty)
                .sections.emptyMessage,
        )
        assertNull(
            pending
                .copy(input = SearchInput())
                .prepareSections(empty)
                .sections.emptyMessage,
        )
    }

    @Test
    fun successfulEmptySearchAndIndexProblemsHaveDifferentPresentation() {
        val search = state(SearchSource.CONTACTS)
        assertEquals(R.string.search_no_matches, search.layout().emptyMessage)
        val limited = search.copy(device = search.device.copy(status = search.device.status.copy(contactsError = IndexIssue.Limited)))
        assertEquals(R.string.search_no_matches, limited.layout().emptyMessage)
        assertFalse(SearchSource.CONTACTS in limited.headers())
        assertNull(
            limited
                .withResult(SearchSource.CONTACTS)
                .headers()
                .getValue(SearchSource.CONTACTS)
                .issue,
        )
        val failure = search.copy(device = search.device.copy(status = search.device.status.copy(contactsError = IndexIssue.Unavailable)))
        assertNull(failure.layout().emptyMessage)
        assertEquals(IndexIssue.Unavailable, failure.headers().getValue(SearchSource.CONTACTS).issue)
    }

    @Test
    fun aGenuineIndexFailureKeepsOtherResultsAndStaysInsideItsSection() {
        val search = state(SearchSource.CONTACTS, SearchSource.APPS).withResult(SearchSource.APPS)
        val failure = search.copy(device = search.device.copy(status = search.device.status.copy(contactsError = IndexIssue.Unavailable)))
        assertEquals(IndexIssue.Unavailable, failure.headers().getValue(SearchSource.CONTACTS).issue)
        assertNull(failure.message)
        assertTrue(failure.hasCurrentResults(SearchSource.APPS))
        assertEquals(
            listOf(result(SearchSource.APPS)),
            failure
                .layout()
                .sections
                .single { it.source == SearchSource.APPS }
                .items
                .map { it.result },
        )
    }

    @Test
    fun accessRequestsFollowUsableSectionsInConfiguredOrder() {
        val order = listOf(SearchSource.FILES, SearchSource.SETTINGS, SearchSource.CALENDAR, SearchSource.APPS, SearchSource.CONTACTS)
        val ready = state(*order.toTypedArray())
            .withResult(SearchSource.SETTINGS)
            .withResult(SearchSource.APPS)
            .withResult(SearchSource.CALENDAR)
            .withoutAccess()
        val search = ready.copy(preferences = ready.preferences.copy(order = order))

        assertEquals(listOf(SearchSource.SETTINGS, SearchSource.APPS, SearchSource.FILES, SearchSource.CALENDAR, SearchSource.CONTACTS), search.headers().keys.toList())
        val granted = search.copy(device = search.device.copy(permissions = DevicePermissions(calendar = true)))
        assertEquals(listOf(SearchSource.SETTINGS, SearchSource.CALENDAR, SearchSource.APPS, SearchSource.FILES, SearchSource.CONTACTS), granted.headers().keys.toList())
        assertEquals(order, search.preferences.order)
    }

    @Test
    fun homeKeepsAppsCloserToTheFieldThanTheCalendarPermissionRequest() {
        val search = state(SearchSource.CALENDAR, SearchSource.APPS).withResult(SearchSource.APPS).withoutAccess()
        val home = search.copy(
            input = SearchInput(),
            results = search.results.copy(query = ""),
            preferences = search.preferences.copy(order = listOf(SearchSource.CALENDAR, SearchSource.APPS)),
        )
        assertEquals(listOf(SearchSource.APPS, SearchSource.CALENDAR), home.headers().keys.toList())
        assertEquals(
            listOf(SearchSource.CALENDAR),
            search
                .filtered(SearchSource.CALENDAR)
                .headers()
                .keys
                .toList(),
        )
    }

    @Test
    fun initialMissingAccessAppearsOnlyForEligibleSections() {
        val search = state(SearchSource.APPS, SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.FILES).withResult(SearchSource.APPS).withoutAccess()
        assertEquals(setOf(SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.FILES), search.headers().filterValues { it.accessAction == SearchAccessAction.Configure }.keys)
        assertTrue(search.headers().values.all { it.issue == null })
        assertNull(search.message)
        val home = search.copy(input = SearchInput(), results = search.results.copy(query = ""))
        assertEquals(setOf(SearchSource.APPS, SearchSource.CALENDAR), home.headers().keys)
        assertEquals(setOf(SearchSource.APPS), home.copy(preferences = home.preferences.copy(calendarWidgetEnabled = false)).headers().keys)
        assertEquals(setOf(SearchSource.APPS), home.copy(device = home.device.copy(permissions = DevicePermissions(calendar = true))).headers().keys)
    }

    @Test
    fun onlyManualHidingRemovesTheAccessActionFromGeneralSearch() {
        val search = state(SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.APPS).withResult(SearchSource.APPS).withoutAccess()
        assertEquals(SearchAccessAction.Configure, search.headers().getValue(SearchSource.CONTACTS).accessAction)
        val hidden = search.copy(preferences = search.preferences.copy(enabled = setOf(SearchSource.APPS)))
        assertEquals(setOf(SearchSource.APPS), hidden.headers().keys)
        assertEquals(
            SearchAccessAction.Configure,
            hidden
                .filtered(SearchSource.CONTACTS)
                .headers()
                .getValue(SearchSource.CONTACTS)
                .accessAction,
        )
        val granted = hidden.copy(device = hidden.device.copy(permissions = DevicePermissions(contacts = true)))
        assertEquals(
            SearchAccessAction.Enable,
            granted
                .filtered(SearchSource.CONTACTS)
                .headers()
                .getValue(SearchSource.CONTACTS)
                .accessAction,
        )
        assertFalse(SearchSource.CONTACTS in granted.headers())
    }

    @Test
    fun disabledAccessSourceIsStillRecognizedInAnExplicitQuery() {
        val session = SearchSession(
            SearchInput("contacts:"),
            SearchConfiguration(enabled = setOf(SearchSource.APPS), matching = MatchOptions()),
        )
        assertEquals(SearchSource.CONTACTS, session.emptyState().sourceFilter)
        assertFalse(session.includes(SearchSource.CONTACTS))
        assertFalse(session.includes(SearchSource.APPS))
    }

    @Test
    fun fileSearchFallsBackToGrantedFoldersWhenSharedAccessIsRevoked() {
        val folder = "content://test/folder"
        val sharedResult = result(SearchSource.FILES).copy(id = "shared", action = ResultAction.OpenSharedFile("/storage/test", "text/plain"))
        val folderResult = result(SearchSource.FILES).copy(id = "folder", action = ResultAction.OpenDocument("content://test/file", "text/plain", folder))
        val search = state(SearchSource.FILES).copy(
            preferences = SearchPreferences(enabled = setOf(SearchSource.FILES), fileAccessMode = FileAccessMode.SHARED_STORAGE, folders = listOf(folder)),
            results = SearchState(query = "query", providers = mapOf(SearchSource.FILES to SearchProviderSnapshot(SearchProviderPhase.Ready, listOf(sharedResult, folderResult)))),
            device = DeviceData(permissions = DevicePermissions(readableFolders = setOf(folder))),
        )
        assertNull(search.headers().getValue(SearchSource.FILES).accessAction)
        assertEquals(listOf(folderResult), search.sources.getValue(SearchSource.FILES).visible)
        val revoked = search.withoutAccess()
        assertTrue(
            revoked.sources
                .getValue(SearchSource.FILES)
                .visible
                .orEmpty()
                .isEmpty(),
        )
        assertEquals(SearchAccessAction.Configure, revoked.headers().getValue(SearchSource.FILES).accessAction)
        assertFalse(offersSharedStorage(29, hasSettingsScreen = true))
        assertFalse(offersSharedStorage(30, hasSettingsScreen = false))
        assertTrue(offersSharedStorage(30, hasSettingsScreen = true))
    }

    @Test
    fun oldIndexResultsDisappearEvenIfThePermissionStillExists() {
        val search = state(SearchSource.CALENDAR).withResult(SearchSource.CALENDAR)
        val original = search.results.providers
            .getValue(SearchSource.CALENDAR)
            .copy(indexGeneration = 1)
        val waiting = search.copy(
            results = search.results.copy(providers = mapOf(SearchSource.CALENDAR to original)),
            device = search.device.copy(status = search.device.status.copy(calendarIndexGeneration = 2, calendarLoading = false)),
        )
        assertNull(waiting.sources.getValue(SearchSource.CALENDAR).visible)
        assertFalse(waiting.hasCurrentResults(SearchSource.CALENDAR))
        assertEquals(R.string.search_in_progress, waiting.layout().emptyMessage)

        val matching = original.copy(displayed = emptyList(), indexGeneration = 2)
        val empty = waiting.copy(results = waiting.results.copy(providers = mapOf(SearchSource.CALENDAR to matching)))
        assertEquals(R.string.search_no_matches, empty.layout().emptyMessage)
        val limited = matching.copy(indexIssue = IndexIssue.Limited)
        val noMatches = empty.copy(results = empty.results.copy(providers = mapOf(SearchSource.CALENDAR to limited)))
        assertEquals(R.string.search_no_matches, noMatches.layout().emptyMessage)
        assertFalse(SearchSource.CALENDAR in noMatches.headers())
        val found = limited.copy(displayed = listOf(result(SearchSource.CALENDAR)))
        val ready = empty.copy(results = empty.results.copy(providers = mapOf(SearchSource.CALENDAR to found)))
        assertNull(ready.headers().getValue(SearchSource.CALENDAR).issue)
        assertTrue(ready.hasCurrentResults(SearchSource.CALENDAR))
        val failed = matching.copy(indexIssue = IndexIssue.Unavailable)
        val warning = empty.copy(results = empty.results.copy(providers = mapOf(SearchSource.CALENDAR to failed)))
        assertEquals(IndexIssue.Unavailable, warning.headers().getValue(SearchSource.CALENDAR).issue)
        assertNull(warning.layout().emptyMessage)
    }

    @Test
    fun pendingSourcesRetainResultsWithoutBecomingKeyboardTargets() {
        val search = state(SearchSource.APPS).withResult(SearchSource.APPS, phase = SearchProviderPhase.Pending)
        assertEquals(listOf(result(SearchSource.APPS)), search.sources.getValue(SearchSource.APPS).visible)
        assertFalse(search.hasCurrentResults(SearchSource.APPS))
        assertNull(search.layout().emptyMessage)
    }

    @Test
    fun newPassiveFileAccessNoticeArrivesWithTheFirstWebResults() {
        val start = state(SearchSource.WEB, SearchSource.FILES).withoutAccess()
        val configured = start.copy(
            preferences = start.preferences.copy(
                searchServices = listOf(SearchService("web", "Web", SearchServiceDestination.Url("https://example.com/?q={query}"), enabled = true)),
            ),
        )
        val home = configured.copy(input = SearchInput(), results = configured.results.copy(query = "")).prepareSections()
        val pending = configured.copy(resultsCurrent = false).prepareSections(home)
        assertTrue(pending.sections.sections.isEmpty())
        val ready = configured.withResult(SearchSource.WEB).prepareSections(pending)
        assertEquals(
            setOf(SearchSource.FILES, SearchSource.WEB),
            ready.sections.sections
                .map { it.source }
                .toSet(),
        )
        assertEquals(
            SearchSectionAction.Access(SearchAccessAction.Configure),
            ready.sections.sections
                .single { it.source == SearchSource.FILES }
                .action,
        )
        val explicit = pending.filtered(SearchSource.FILES).prepareSections(home)
        assertEquals(
            SearchSectionAction.Access(SearchAccessAction.Configure),
            explicit.sections.sections
                .single()
                .action,
        )
    }

    @Test
    fun moreAddsTheChosenNumberOfRowsOnEveryTap() {
        val results = List(90) { index -> result(SearchSource.SETTINGS).copy(id = "setting:$index") }
        val base = state(SearchSource.SETTINGS)
        val provider = SearchProviderSnapshot(SearchProviderPhase.Ready, results, origin = SearchResultOrigin("query", null))
        for (columns in 1..2) {
            for (rows in listOf(5, 10, 15, 20)) {
                val preferences = base.preferences.copy(
                    expandedResultLimit = rows,
                    resultColumns = base.preferences.resultColumns.withColumns(SearchSource.SETTINGS, columns),
                )
                var current = base.copy(preferences = preferences, results = base.results.copy(providers = mapOf(SearchSource.SETTINGS to provider))).prepareSections()
                for (tap in 1..2) {
                    current = current.copy(expansion = requireNotNull(current.expandSection(SearchSource.SETTINGS))).prepareSections()
                    val section = current.sections.sections.single { it.source == SearchSource.SETTINGS }
                    assertEquals(4 + tap * rows * columns, section.items.size)
                }
            }
        }
    }

    @Test
    fun anExpandedSectionKeepsItsRowsAndActionUntilItsOwnResultsArrive() {
        val settings = List(7) { index -> result(SearchSource.SETTINGS).copy(id = "setting:$index") }
        val original = state(SearchSource.APPS, SearchSource.SETTINGS).withResult(SearchSource.APPS).let { state ->
            val providers = state.results.providers + (
                SearchSource.SETTINGS to SearchProviderSnapshot(SearchProviderPhase.Ready, settings, origin = SearchResultOrigin("query", null))
            )
            state.copy(results = state.results.copy(providers = providers)).prepareSections()
        }
        val expansion = requireNotNull(original.expandSection(SearchSource.SETTINGS))
        val legacyExpansion = SearchExpansion.restore(listOf("query", "query", "", SearchSource.SETTINGS.name, "10"))
        assertEquals(expansion, legacyExpansion)
        val expanded = original.copy(expansion = SearchExpansion.restore(expansion.save())).prepareSections()
        val pending = expanded
            .copy(
                input = SearchInput("quer"),
                results = expanded.results.copy(
                    query = "quer",
                    providers = expanded.results.providers + (
                        SearchSource.SETTINGS to expanded.results.providers
                            .getValue(SearchSource.SETTINGS)
                            .copy(phase = SearchProviderPhase.Pending)
                    ),
                ),
            ).let { it.copy(expansion = it.expansion?.withCurrentResults(it)).prepareSections() }

        val pendingSection = pending.sections.sections.single { it.source == SearchSource.SETTINGS }
        assertEquals(settings, pendingSection.items.map { it.result })
        assertEquals(SearchSectionAction.Collapse(enabled = false), pendingSection.action)
        assertNull(pending.collapseSection(SearchSource.SETTINGS))
        assertFalse(pending.hasCurrentResults(SearchSource.SETTINGS))
        assertTrue(pending.hasCurrentResults(SearchSource.APPS))

        val completed = pending
            .copy(
                results = pending.results.copy(
                    providers = pending.results.providers + (
                        SearchSource.SETTINGS to SearchProviderSnapshot(SearchProviderPhase.Ready, settings, origin = SearchResultOrigin("quer", null))
                    ),
                ),
            ).let { it.copy(expansion = it.expansion?.withCurrentResults(it)).prepareSections() }
        val completedSection = completed.sections.sections.single { it.source == SearchSource.SETTINGS }
        assertEquals(settings.take(4), completedSection.items.map { it.result })
        assertEquals(SearchSectionAction.More(enabled = true, canCollapse = false), completedSection.action)
    }

    @Test
    fun visibleFilesSupportEnterAndMoreWhileTheIndexRefreshes() {
        val results = List(8) { id ->
            result(SearchSource.FILES).copy(id = "$id", action = ResultAction.OpenSharedFile("/storage/$id.txt", "text/plain"))
        }
        val provider = SearchProviderSnapshot(SearchProviderPhase.Ready, results, indexGeneration = 7)
        val status = SourceStatus(appsLoading = false, filesLoading = true, fileIndexGeneration = 7)
        val search = state(SearchSource.FILES)
            .copy(
                preferences = SearchPreferences(enabled = setOf(SearchSource.FILES), fileAccessMode = FileAccessMode.SHARED_STORAGE),
                results = SearchState(query = "query", providers = mapOf(SearchSource.FILES to provider)),
                device = DeviceData(permissions = DevicePermissions(sharedStorage = true), status = status),
                displayReady = true,
            ).prepareSections()

        assertTrue(search.hasCurrentResults(SearchSource.FILES))
        assertEquals(results.first(), resultForKeyboardSelection(search, search, results.first()))
        assertEquals(
            SearchSectionAction.More(enabled = true, canCollapse = false),
            search.sections.sections
                .single()
                .action,
        )
        assertNotNull(search.expandSection(SearchSource.FILES))

        val stale = listOf(
            search.withoutAccess(),
            search.copy(resultsCurrent = false),
            search.copy(device = search.device.copy(status = status.copy(fileIndexGeneration = 8))),
            search.copy(results = search.results.copy(providers = mapOf(SearchSource.FILES to provider.copy(phase = SearchProviderPhase.Pending)))),
        )
        for (latest in stale) {
            assertFalse(latest.hasCurrentResults(SearchSource.FILES))
            assertNull(resultForKeyboardSelection(search, latest, results.first()))
            assertNull(latest.prepareSections().expandSection(SearchSource.FILES))
        }
    }

    @Test
    fun displayedFilesShowParentPathsOnlyForDuplicateNames() {
        val search = state(SearchSource.FILES).filtered(SearchSource.FILES)

        fun file(
            name: String,
            path: String,
        ) = SearchResult(
            id = "$path/$name",
            title = name,
            subtitle = "",
            source = SearchSource.FILES,
            score = 1,
            action = ResultAction.OpenDocument("content://files/$path/$name", "text/plain"),
            details = SearchResultDetails.File(FileCategory.Other, parentPath = path),
        )
        val results = listOf(file("invoice.txt", "Docs/North"), file("invoice.txt", "Docs/South"), file("notes.txt", "Docs/South"))
        val provider = SearchProviderSnapshot(SearchProviderPhase.Ready, results)
        val cards = search
            .copy(results = search.results.copy(providers = mapOf(SearchSource.FILES to provider)))
            .layout()
            .sections
            .single()
            .items
            .map { (it.card as SearchRowCard).subtitle }
        assertEquals(listOf(SearchCardText.FilePath("Docs/North"), SearchCardText.FilePath("Docs/South"), null), cards)
    }

    @Test
    fun fileLimitsKeepNormalResultsAndEmptyStateWhileSourceFailuresRemainVisible() {
        val search = state(SearchSource.FILES)
        val limited = search.copy(device = search.device.copy(status = search.device.status.copy(filesError = IndexIssue.Limited)))
        val unavailable = search.copy(device = search.device.copy(status = search.device.status.copy(filesError = IndexIssue.Unavailable)))
        for (empty in listOf(limited, limited.filtered(SearchSource.FILES))) {
            assertEquals(R.string.search_no_matches, empty.layout().emptyMessage)
            assertFalse(SearchSource.FILES in empty.headers())
            val found = empty.withResult(SearchSource.FILES)
            assertNull(found.headers().getValue(SearchSource.FILES).issue)
            assertTrue(found.hasCurrentResults(SearchSource.FILES))
        }
        assertEquals(IndexIssue.Unavailable, unavailable.headers().getValue(SearchSource.FILES).issue)
        assertEquals(
            IndexIssue.Unavailable,
            unavailable
                .withResult(SearchSource.FILES)
                .headers()
                .getValue(SearchSource.FILES)
                .issue,
        )
        assertEquals(
            SearchAccessAction.Configure,
            limited
                .withoutAccess()
                .headers()
                .getValue(SearchSource.FILES)
                .accessAction,
        )
    }

    @Test
    fun anEmptyFileIndexIsPendingUntilItsScanFinishes() {
        val search = state(SearchSource.FILES)
        val scanning = search.copy(device = search.device.copy(status = SourceStatus(appsLoading = false, filesLoading = true)))
        assertTrue(scanning.layout().showLoading)
        assertEquals(R.string.search_in_progress, scanning.layout().emptyMessage)
        assertEquals(R.string.search_no_matches, search.layout().emptyMessage)
    }

    private fun state(vararg sources: SearchSource) = SearchUiState(
        input = SearchInput("query"),
        results = SearchState(query = "query", providers = sources.associateWith { SearchProviderSnapshot(SearchProviderPhase.Ready) }),
        preferences = SearchPreferences(enabled = sources.toSet(), folders = listOf("folder")),
        device = DeviceData(
            permissions = DevicePermissions(contacts = true, calendar = true, readableFolders = setOf("folder")),
            status = SourceStatus(appsLoading = false, contactsIndexed = true),
        ),
        resultsCurrent = true,
    )

    private fun SearchUiState.withResult(
        source: SearchSource,
        phase: SearchProviderPhase = SearchProviderPhase.Ready,
    ) = copy(results = results.copy(providers = results.providers + (source to SearchProviderSnapshot(phase, listOf(result(source))))))

    private fun SearchUiState.filtered(source: SearchSource) = copy(
        input = SearchInput("${source.queryPrefixes.first()}:"),
        results = results.copy(sourceFilter = source),
    )

    private fun SearchUiState.withoutAccess() = copy(device = device.copy(permissions = DevicePermissions()))

    private fun result(source: SearchSource) = SearchResult(source.name, source.name, "", source, 1, ResultAction.Copy(source.name))

    private fun SearchUiState.layout() = copy(displayReady = true).searchSections(workspaceVisible = false, recognizedMath = false)

    private fun SearchUiState.headers(): Map<SearchSource, SearchGridItem.Header> = layout()
        .sectionLayouts(rankStartsAtStart = true)
        .associate { it.header.source to it.header }
}
