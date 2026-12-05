package com.simad.global_search.core.settings

import kotlinx.serialization.json.Json

internal object SearchServiceCatalog {
    val services: List<SearchService> by lazy {
        val resource = requireNotNull(SearchServiceCatalog::class.java.getResourceAsStream("/search-services.json"))
        resource.bufferedReader().use { Json.decodeFromString(it.readText()) }
    }
}
