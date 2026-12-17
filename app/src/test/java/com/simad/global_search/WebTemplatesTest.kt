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
    fun serviceSelectionMigratesAndPreservesExplicitEmptySelection() {
        assertEquals(setOf("YANDEX"), enabledServices("""{"engine":"YANDEX"}"""))
        assertEquals(setOf("CUSTOM"), enabledServices("""{"engine":"CUSTOM"}"""))
        assertEquals(setOf("DUCKDUCKGO"), enabledServices("{}"))
        assertEquals(emptySet<String>(), enabledServices("""{"engines":[],"engine":"GOOGLE"}"""))
        assertEquals(
            setOf("GOOGLE", "RUSTORE"),
            enabledServices("""{"engines":["GOOGLE","RUSTORE","REMOVED","GOOGLE"],"engine":"YANDEX"}"""),
        )
    }

    @Test
    fun olderEngineSelectionsKeepTheirPreviouslyRenderedOrder() {
        val legacy = """{"engines":["RUSTORE","GOOGLE","CUSTOM"]}"""
        val restored = PreferencesCodec.decodeSettings(settings = legacy)
        assertEquals(listOf("GOOGLE", "RUSTORE", "CUSTOM"), restored.searchServices.map { it.id })
    }

    @Test
    fun storesMultipleWebsitesWithoutRestoringDeletedDefaults() {
        val legacy = """{"engines":[],"customUrl":"https://a.example/?q={query}"}"""
        val migrated = PreferencesCodec.decodeSettings(settings = legacy)
        val first = migrated.previousSearchServices.single { it.id == "CUSTOM" }
        assertFalse(first.enabled)
        assertEquals("https://a.example/?q={query}", (first.destination as SearchServiceDestination.Url).template)
        val second = SearchService(id = "second", title = "Second", destination = SearchServiceDestination.Url("https://b.example/?q={query}"), enabled = true)
        val saved = migrated.copy(searchServices = listOf(second))
        assertEquals(saved, PreferencesCodec.decodeSettings(settings = PreferencesCodec.encodeSettings(saved)))
        val empty = saved.copy(searchServices = emptyList())
        assertTrue(PreferencesCodec.decodeSettings(settings = PreferencesCodec.encodeSettings(empty)).searchServices.isEmpty())
    }

    private fun enabledServices(settings: String) = PreferencesCodec
        .decodeSettings(settings = settings)
        .searchServices
        .map { it.id }
        .toSet()

    @Test
    fun savesAnAppServiceWithItsLaunchTargetAndNoUrl() {
        val service = SearchService(
            id = "open-app",
            title = "My app",
            destination = SearchServiceDestination.App("com.example.app/com.example.app.MainActivity"),
            enabled = true,
        )
        val prefs = PreferencesCodec.decodeSettings(settings = "{}").copy(searchServices = listOf(service))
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
