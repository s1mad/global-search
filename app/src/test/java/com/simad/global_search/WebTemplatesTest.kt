package com.simad.global_search

import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.WebTemplates
import com.simad.global_search.data.preferences.PreferencesCodec
import org.junit.Assert.*
import org.junit.Test

class WebTemplatesTest {
    @Test
    fun builtInTemplatesAreHttpsAndContainQuery() {
        assertTrue(SearchServiceCatalog.services.isNotEmpty())
        assertTrue(SearchServiceCatalog.services.all { it.valid })
    }

    @Test
    fun savesAnAppServiceWithItsLaunchTargetAndNoUrl() {
        val service = SearchService(
            id = "open-app",
            title = "My app",
            destination = SearchServiceDestination.App("com.example.app/com.example.app.MainActivity"),
            enabled = true,
        )
        val prefs = PreferencesCodec.decodeSettings(settings = null).copy(searchServices = listOf(service))
        val restored = PreferencesCodec.decodeSettings(settings = PreferencesCodec.encodeSettings(prefs))
        assertEquals(service.copy(title = "com.example.app"), restored.searchServices.single())
        assertTrue(service.valid)
        assertFalse(service.copy(destination = SearchServiceDestination.App(null)).valid)
        assertFalse(service.copy(destination = SearchServiceDestination.App("com.example.app/")).valid)
    }

    @Test
    fun customTemplatesRejectUnsafeOrIncompleteUrls() {
        listOf(
            "javascript:{query}",
            "file:///{query}",
            "http://example.com?q={query}",
            "https://example.com?q=static",
            "https://user:password@example.com/{query}",
        ).forEach {
            assertFalse(
                it,
                WebTemplates.isValid(it),
            )
        }
        assertTrue(WebTemplates.isValid("https://example.com/?q={query}"))
    }
}
