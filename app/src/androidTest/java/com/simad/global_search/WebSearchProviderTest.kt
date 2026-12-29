package com.simad.global_search

import android.content.ComponentName
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.SearchActivityHistory
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.providers.web.WebSearchProvider
import com.simad.global_search.platform.AppIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WebSearchProviderTest {
    @Test
    fun anAppServicePublishesItsActionBeforeLoadingTheIcon() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val component = ComponentName(context, SearchActivity::class.java)
        val service = SearchService(id = "app", title = "App", destination = SearchServiceDestination.App(component.flattenToString()))
        val preferences = object : PreferencesRepository {
            override val state = MutableStateFlow(SearchPreferences(searchServices = listOf(service)))
            override val activity = MutableStateFlow(SearchActivityHistory())

            override fun clearHistory() = Unit

            override fun clearLaunchStatistics() = Unit

            override fun update(transform: (SearchPreferences) -> SearchPreferences) = Unit

            override fun record(
                id: String,
                title: String,
                source: SearchSource,
                query: String,
            ) = Unit
        }
        val query = "camera"
        val request = SearchRequest(query, SearchNormalizer.normalize(query), MatchOptions())

        AppIcons.invalidate(component.packageName)
        try {
            assertNull(AppIcons.cached(component))
            val result = WebSearchProvider(preferences).search(request).first().single()
            assertEquals(ResultAction.CopyAndOpenApp(component, query), result.action)
            assertNull(AppIcons.cached(component))
            assertNotNull(AppIcons.load(context, component))
        } finally {
            AppIcons.invalidate(component.packageName)
        }
    }
}
