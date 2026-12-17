package com.simad.global_search

import android.content.ComponentName
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.presentResult
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.presentation.SearchBrandArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServiceArtworkTest {
    @Test
    fun catalogUsesInstalledLauncherIconsAndRestoresBrandArtworkAfterRemoval() {
        val packages = mapOf(
            "GOOGLE" to "com.google.android.googlequicksearchbox",
            "YANDEX" to "com.yandex.searchapp",
            "DUCKDUCKGO" to "com.duckduckgo.mobile.android",
            "BING" to "com.microsoft.bing",
            "GOOGLE_PLAY" to "com.android.vending",
            "RUSTORE" to "ru.vk.store",
            "CHATGPT" to "com.openai.chatgpt",
            "CLAUDE" to "com.anthropic.claude",
            "GEMINI" to "com.google.android.apps.bard",
            "PERPLEXITY" to "ai.perplexity.app.android",
            "BRAVE" to "com.brave.browser",
            "WIKIPEDIA" to "org.wikipedia",
            "YOUTUBE" to "com.google.android.youtube",
            "GITHUB" to "com.github.android",
            "ECOSIA" to "com.ecosia.android",
            "STARTPAGE" to "com.startpage.app",
        )
        assertEquals(SearchServiceCatalog.services.map { it.id }.toSet(), packages.keys)
        for (service in SearchServiceCatalog.services) {
            val app = app(packages.getValue(service.id), service.title)
            val unrelated = app("org.example.placeholder", service.title)
            assertArtwork(service, listOf(unrelated, app), app.component)
            assertArtwork(service, listOf(unrelated), brand = SearchBrandArtwork.valueOf(service.id))
        }
    }

    @Test
    fun alternatePackagesAndExactCustomLauncherAreResolvedFromTheAppIndex() {
        val google = SearchServiceCatalog.services.single { it.id == "GOOGLE" }
        val googleGo = app("com.google.android.apps.searchlite", "Google Go")
        val googleFull = app("com.google.android.googlequicksearchbox", "Google")
        assertArtwork(google, listOf(googleGo), googleGo.component)
        assertArtwork(google, listOf(googleGo, googleFull), googleFull.component)

        val yandex = SearchServiceCatalog.services.single { it.id == "YANDEX" }
        val yandexStart = app("ru.yandex.searchplugin", "Yandex Start")
        assertArtwork(yandex, listOf(yandexStart), yandexStart.component)

        val selected = app("example.selected", "Selected")
        val sibling = selected.copy(component = ComponentName(selected.component.packageName, "example.selected.Other"))
        val custom = SearchService(
            id = "selected",
            title = "Old shortcut",
            localizedTitles = mapOf("ru" to "Старое имя"),
            destination = SearchServiceDestination.App(selected.component.flattenToShortString()),
        )
        assertArtwork(custom, listOf(sibling, selected), selected.component, title = "Selected")
        assertArtwork(custom, listOf(sibling), title = "example.selected")
        assertArtwork(custom, listOf(selected.copy(label = "Updated")), selected.component, title = "Updated")
    }

    private fun assertArtwork(
        service: SearchService,
        apps: List<AppEntry>,
        component: ComponentName? = null,
        brand: SearchBrandArtwork? = null,
        title: String = service.titleFor("ru"),
    ) {
        val device = DeviceData(apps = apps)
        val preferences = SearchPreferences(searchServices = listOf(service), previousSearchServices = listOf(service))
        val settings = SettingsUiState(preferences = preferences, device = device)
        val action = ResultAction.OpenUrl(url = "https://example.com/search?q=sample")
        val result = SearchResult(
            id = "web:${service.id}",
            title = service.title,
            subtitle = "",
            source = SearchSource.WEB,
            score = 1,
            action = action,
            details = SearchResultDetails.Service(service),
        )
        val presented = SearchUiState(preferences = preferences, device = device).presentResult(result)
        val card = presented.card as SearchResultCard.Web
        assertEquals(action, presented.result.action)
        val active = settings.activeServices.single().presentation
        val previous = settings.previousServices.single().presentation
        assertEquals(title, active.titleFor("ru"))
        assertEquals(title, previous.titleFor("ru"))
        assertEquals(title, card.titleFor("ru"))
        val icons = listOfNotNull(
            active.icon,
            previous.icon,
            settings.serviceCatalog
                .firstOrNull { it.service == service }
                ?.presentation
                ?.icon,
            card.icon,
        )
        for (icon in icons) {
            assertEquals(component, icon.artwork.component)
            assertEquals(brand, icon.artwork.brand)
            assertNull(icon.websiteIcon)
        }
    }

    private fun app(
        packageName: String,
        label: String,
    ) = AppEntry(ComponentName(packageName, "$packageName.Launcher"), label, emptyMap())
}
