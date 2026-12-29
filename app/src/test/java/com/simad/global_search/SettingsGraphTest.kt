package com.simad.global_search

import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.SettingsGraph
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsGraphTest {
    @Test
    fun indexedItemsHaveUniqueIdsAndReachableOwners() {
        val items = SettingsCatalog.searchItems(supportsSharedStorage = true)
        val ids = items.map { it.item.id }.toSet()
        assertEquals(items.size, ids.size)
        assertTrue(SettingId.entries.all { it.id in ids })
        SettingsSection.entries.forEach { section ->
            val path = SettingsCatalog.pathTo(section)
            assertEquals(SettingsSection.MAIN, path.first())
            assertEquals(section, path.last())
            assertEquals(path.size, path.toSet().size)
        }
        items.forEach { indexed ->
            assertEquals(indexed.page, SettingsCatalog.pageFor(indexed.item.id, supportsSharedStorage = true))
            if (indexed != SettingsCatalog.home) {
                val rendered = renderedItems(indexed.page, SettingsBindings(SettingsUiState(), supportsSharedStorage = true))
                    .flatMap { it.targets }
                    .single { it.id == indexed.item.id }
                assertSame(indexed.item, rendered)
            }
        }
    }

    @Test
    fun mainResultsKeepTheirDeclarationOrder() {
        val ids = SettingsCatalog
            .searchItems(supportsSharedStorage = true)
            .filter { it.page == SettingsSection.MAIN }
            .map { it.item.id }
        assertEquals(
            listOf(
                SettingId.MAIN.id,
                SettingId.SOURCES.id,
                SettingId.SEARCH.id,
                SettingId.APPEARANCE.id,
                "transfer",
            ),
            ids,
        )
    }

    @Test
    fun indexedTargetsMatchRenderedTargetsWithAndWithoutStorageSupport() {
        val defaults = SettingsUiState()
        val configured = SettingsUiState(
            preferences = SearchPreferences(
                calendarDays = 14,
                calendarDisplay = defaults.preferences.calendarDisplay.copy(countdownHours = 2, soonMinutes = 20),
                searchServices = SearchServiceCatalog.defaults,
            ),
        )
        for (supported in listOf(false, true)) {
            val indexed = SettingsCatalog.searchItems(supportsSharedStorage = supported)
            for (state in listOf(defaults, configured)) {
                val bindings = SettingsBindings(state, supportsSharedStorage = supported)
                SettingsSection.entries.forEach { section ->
                    val declared = indexed.filter { it.page == section && it != SettingsCatalog.home }.map { it.item.id }.toSet()
                    val rendered = renderedItems(section, bindings).flatMap { block -> block.targets.map { it.id } }
                    assertEquals(section.name, declared, rendered.toSet())
                    assertEquals(section.name, rendered.size, rendered.toSet().size)
                }
            }
        }
    }

    @Test
    fun linksLandInTheirOwnerAndOptionsRetainTheirAncestors() {
        assertEquals(SettingsSection.MAIN, SettingsCatalog.pageFor(SettingId.APPEARANCE.id, supportsSharedStorage = true))
        assertEquals(SettingsSection.CALENDAR, SettingsCatalog.pageFor(SettingId.CALENDAR_COLORS.id, supportsSharedStorage = true))
        val option = checkNotNull(SettingsCatalog.pageFor("calendarCountdownHours:1", supportsSharedStorage = true))
        assertEquals(
            listOf(SettingsSection.MAIN, SettingsSection.SOURCES, SettingsSection.CALENDAR, SettingsSection.CALENDAR_COUNTDOWN),
            SettingsCatalog.pathTo(option),
        )
    }

    @Test
    fun providersAndOrderHaveSeparateCanonicalPaths() {
        assertEquals(
            listOf(SettingsSection.MAIN, SettingsSection.SEARCH, SettingsSection.SOURCE_ORDER),
            SettingsCatalog.pathTo(SettingsSection.SOURCE_ORDER),
        )
        assertEquals(SettingsSection.APPS, SettingsCatalog.pageFor(SettingId.APP_ROWS.id, supportsSharedStorage = true))
        assertEquals(SettingsSection.SMS, SettingsCatalog.pageFor(SettingId.SMS_COLUMNS.id, supportsSharedStorage = true))
        assertEquals(SettingsSection.FILES, SettingsCatalog.pageFor("SHARED_STORAGE", supportsSharedStorage = true))
        assertEquals(null, SettingsCatalog.pageFor("SHARED_STORAGE", supportsSharedStorage = false))
        assertEquals(SettingsSection.SERVICES, SettingsCatalog.pageFor(SettingId.WEB_ROWS.id, supportsSharedStorage = true))
        assertEquals(SettingsSection.EXPANDED_RESULTS, SettingsCatalog.pageFor("expanded:20", supportsSharedStorage = true))
    }

    @Test
    fun builtInTargetsSurviveConfigurationAndUserRecordsStayOutOfTheIndex() {
        val preset = SearchServiceCatalog.services.first()
        val folder = "content://folders/custom"
        val service = SearchService(
            id = "custom_test",
            title = "Custom search service",
            destination = SearchServiceDestination.Url("https://example.com/?q={query}"),
        )
        val state = SettingsUiState(preferences = SearchPreferences(searchServices = listOf(preset.copy(enabled = true), service.copy(enabled = true)), folders = listOf(folder)))
        val services = renderedItems(SettingsSection.SERVICE_CATALOG, SettingsBindings(state, supportsSharedStorage = true)).flatMap { it.targets }
        val folders = renderedItems(SettingsSection.FILE_FOLDERS, SettingsBindings(state, supportsSharedStorage = true)).flatMap { it.targets }

        assertEquals(1, services.count { it.id == "preset:${preset.id}" })
        assertFalse(services.any { service.id in it.id })
        assertEquals(listOf("AddFolder:primary"), folders.map { it.id })
    }

    private fun renderedItems(
        section: SettingsSection,
        bindings: SettingsBindings,
    ) = (SettingsGraph.definition(section) as? SettingsPage.ListPage)?.bind(bindings).orEmpty()
}
