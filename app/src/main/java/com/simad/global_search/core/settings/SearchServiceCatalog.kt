package com.simad.global_search.core.settings

import kotlinx.serialization.json.Json

internal object SearchServiceCatalog {
    val services: List<SearchService> by lazy {
        val resource = requireNotNull(SearchServiceCatalog::class.java.getResourceAsStream("/search-services.json"))
        resource.bufferedReader().use { Json.decodeFromString(it.readText()) }
    }

    val defaults: List<SearchService> by lazy {
        val presetsById = services.associateBy { it.id }
        listOf("GOOGLE", "YANDEX", "DUCKDUCKGO", "CHATGPT", "GOOGLE_PLAY", "RUSTORE")
            .map { presetsById.getValue(it).copy(enabled = true) }
    }

    fun preset(id: String): SearchService? = services.find { it.id == id }

    fun isOriginal(service: SearchService): Boolean = preset(service.id) == service.copy(enabled = false)

    fun brandId(destination: SearchServiceDestination): String? = when (destination) {
        is SearchServiceDestination.Assistant -> destination.name

        is SearchServiceDestination.App -> null

        is SearchServiceDestination.Url -> when (WebTemplates.iconOrigin(destination.template)?.host?.removePrefix("www.")) {
            "google.com", "google.ru" -> "GOOGLE"
            "yandex.ru", "yandex.com", "ya.ru" -> "YANDEX"
            "duckduckgo.com" -> "DUCKDUCKGO"
            "bing.com" -> "BING"
            "play.google.com" -> "GOOGLE_PLAY"
            "rustore.ru" -> "RUSTORE"
            "chatgpt.com" -> "CHATGPT"
            "claude.ai" -> "CLAUDE"
            "perplexity.ai" -> "PERPLEXITY"
            "gemini.google.com" -> "GEMINI"
            "search.brave.com" -> "BRAVE"
            "youtube.com", "m.youtube.com" -> "YOUTUBE"
            "wikipedia.org", "en.wikipedia.org", "ru.wikipedia.org" -> "WIKIPEDIA"
            "github.com" -> "GITHUB"
            "ecosia.org" -> "ECOSIA"
            "startpage.com" -> "STARTPAGE"
            else -> null
        }
    }
}
