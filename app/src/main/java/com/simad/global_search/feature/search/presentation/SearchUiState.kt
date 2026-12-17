package com.simad.global_search.feature.search.presentation

import android.graphics.Bitmap
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchState

internal data class SearchUiState(
    val input: SearchInput = SearchInput(),
    val results: SearchState = SearchState(),
    val preferences: SearchPreferences = SearchPreferences(),
    val device: DeviceData = DeviceData(),
    val message: SearchMessage? = null,
    val copiedResult: CopiedResult? = null,
    val resultsCurrent: Boolean = false,
    val displayReady: Boolean = false,
    val expansion: SearchExpansion? = null,
    val calculation: SearchCalculation = SearchCalculation(),
    val sections: SearchSections = SearchSections.Empty,
    val websiteIcons: Map<SearchServiceDestination, Bitmap> = emptyMap(),
) {
    val sourceFilter: SearchSource?
        get() = results.sourceFilter

    val appsByComponent by lazy { device.apps.associateBy { it.component } }

    internal val sources: Map<SearchSource, SearchSourceSnapshot> by lazy { sourceSnapshots() }

    fun prepareSections(previous: SearchUiState? = null): SearchUiState = copy(
        sections = searchSections(
            workspaceVisible = calculation.workspaceVisible,
            recognizedMath = calculation.recognizedMath,
            previousNoticeSources = previous
                ?.sections
                ?.sections
                .orEmpty()
                .mapTo(mutableSetOf()) { it.source },
            previousCalculations = previous
                ?.sections
                ?.sections
                .orEmpty()
                .firstOrNull { it.source == SearchSource.CALCULATOR }
                ?.items
                .orEmpty(),
            expandedResults = expansion?.counts.orEmpty(),
            retainEmptyMessage = previous?.sections?.emptyMessage != null && previous.sourceFilter == sourceFilter &&
                previous.input.parsed.query
                    .isNotBlank() && input.parsed.query.isNotBlank(),
        ),
    )

    fun hasCurrentResults(source: SearchSource): Boolean = if (source == SearchSource.CALCULATOR && calculation.awaitingAnswer) {
        false
    } else {
        sources[source]?.current ?: resultsCurrent
    }

    val appsReadyForInitialDisplay: Boolean
        get() = SearchSource.APPS !in preferences.enabled ||
            (sourceFilter != null && sourceFilter != SearchSource.APPS) ||
            (resultsCurrent && SearchSource.APPS !in results.pendingSources)
}

data class CopiedResult(
    val id: String,
    val text: String,
    val sequence: Long,
    val conversionSide: ConversionSide? = null,
) {
    internal fun matches(
        id: String,
        text: String?,
    ): Boolean = this.id == id && this.text == text
}
