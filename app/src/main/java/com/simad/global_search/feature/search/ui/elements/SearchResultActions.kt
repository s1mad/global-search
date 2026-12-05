package com.simad.global_search.feature.search.ui.elements

import android.content.ComponentName
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.search.model.ConversionAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.platform.SearchBrowser

internal class SearchResultActions(
    val execute: (SearchResultSelection) -> Unit,
    val convert: (SearchResult, ConversionAction) -> String?,
    val browsers: (String) -> List<SearchBrowser>,
    val appInfo: (ComponentName) -> Unit,
    val shortcut: (ComponentName, String) -> Unit,
    val aliases: (AppEntry) -> Unit,
)
