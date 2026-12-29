package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.device.canSearch
import com.simad.global_search.data.device.fileSearchMode
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultOrigin
import com.simad.global_search.feature.search.model.includesSearchSource

internal enum class SearchAccessAction { Configure, Enable }

internal data class SearchSourceSnapshot(
    val visible: List<SearchResult>?,
    val phase: SearchProviderPhase,
    val issue: IndexIssue?,
    val accessAction: SearchAccessAction?,
    val analysis: SearchAnalysis?,
    val current: Boolean,
    val origin: SearchResultOrigin?,
)

internal fun SearchUiState.sourceSnapshots(): Map<SearchSource, SearchSourceSnapshot> {
    val enabled = preferences.enabled.filter { source ->
        (results.sourceFilter == null || results.sourceFilter in preferences.enabled) && results.sourceFilter.includesSearchSource(source)
    }
    val fileMode = device.permissions.fileSearchMode(preferences)
    return (enabled + listOfNotNull(results.sourceFilter)).associateWith { source ->
        val provider = results.providers[source]
        val indexGeneration = when (source) {
            SearchSource.FILES -> device.status.fileIndexGeneration
            SearchSource.CALENDAR -> device.status.calendarIndexGeneration
            else -> null
        }
        val matchesIndex = indexGeneration == null || provider?.indexGeneration == null || provider.indexGeneration == indexGeneration
        val canSearch = if (source == SearchSource.FILES) fileMode != null else device.permissions.canSearch(source, preferences)
        val isEnabled = source in preferences.enabled
        val participatesOnHome = source == SearchSource.CALENDAR && preferences.calendarWidgetEnabled
        val accessAction = when {
            !canSearch && results.sourceFilter == source -> SearchAccessAction.Configure
            !canSearch && isEnabled && (input.text.isNotBlank() || participatesOnHome) -> SearchAccessAction.Configure
            canSearch && !isEnabled && results.sourceFilter == source -> SearchAccessAction.Enable
            else -> null
        }
        val visible = if (isEnabled && matchesIndex) {
            provider?.displayed?.filter { result ->
                when (source) {
                    SearchSource.CONTACTS -> device.permissions.contacts || when (result.action) {
                        is ResultAction.ContactMenu -> !result.action.requiresAccess
                        is ResultAction.Dial -> !result.action.requiresAccess
                        else -> false
                    }

                    SearchSource.CALENDAR -> canSearch

                    SearchSource.SMS -> canSearch && (result.sms?.contactName == null || device.permissions.contacts)

                    SearchSource.FILES -> canSearch && when (result.action) {
                        is ResultAction.OpenSharedFile -> {
                            fileMode == FileAccessMode.SHARED_STORAGE
                        }

                        is ResultAction.OpenDocument -> {
                            result.action.root == null ||
                                (result.action.root in preferences.folders && result.action.root in device.permissions.readableFolders)
                        }

                        else -> {
                            true
                        }
                    }

                    else -> true
                }
            }
        } else {
            null
        }
        val issueCode = when (source) {
            SearchSource.APPS -> device.status.appsError
            SearchSource.CALENDAR -> if (provider?.indexGeneration != null) provider.indexIssue.takeIf { matchesIndex } else device.status.calendarError
            SearchSource.CONTACTS -> device.status.contactsError
            SearchSource.FILES -> device.status.filesError
            SearchSource.SMS -> provider?.indexIssue
            else -> null
        }
        val issue = when {
            !canSearch || !isEnabled -> null
            resultsCurrent && provider?.phase == SearchProviderPhase.Failed -> IndexIssue.Unavailable
            else -> issueCode?.takeUnless { it == IndexIssue.Limited }
        }
        val waitingForIndex = canSearch && isEnabled && issue == null && when (source) {
            SearchSource.APPS -> device.status.appsLoading && visible.isNullOrEmpty()
            SearchSource.CONTACTS -> !device.status.contactsIndexed && input.parsed.query.isNotBlank()
            SearchSource.FILES -> device.status.filesLoading && input.parsed.query.isNotBlank() && visible.isNullOrEmpty()
            SearchSource.CALENDAR -> device.status.calendarLoading
            else -> false
        }
        val current = resultsCurrent && matchesIndex && provider?.phase != SearchProviderPhase.Pending && !waitingForIndex
        SearchSourceSnapshot(
            visible = visible,
            origin = provider?.origin.takeIf { matchesIndex },
            phase = when {
                (!canSearch && visible.isNullOrEmpty()) || !isEnabled -> SearchProviderPhase.Ready
                !current -> SearchProviderPhase.Pending
                provider?.phase == SearchProviderPhase.Failed || (issue == IndexIssue.Unavailable && visible.isNullOrEmpty()) -> SearchProviderPhase.Failed
                else -> SearchProviderPhase.Ready
            },
            issue = issue,
            accessAction = accessAction,
            analysis = provider?.analysis.takeIf { current },
            current = current && isEnabled && provider?.phase != SearchProviderPhase.Failed && (source != SearchSource.FILES || canSearch),
        )
    }
}
