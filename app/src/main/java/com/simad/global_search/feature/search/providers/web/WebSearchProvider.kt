package com.simad.global_search.feature.search.providers.web

import android.content.ComponentName
import android.net.Uri
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SearchUrlKind
import com.simad.global_search.data.apps.AppsRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

class WebSearchProvider
    @Inject
    constructor(
        preferences: PreferencesRepository,
        private val apps: AppsRepository,
    ) : SearchProvider {
        override val source = SearchSource.WEB

        private val services = preferences.state.map { it.searchServices }.distinctUntilChanged()

        override fun search(request: SearchRequest) = services
            .map { configured ->
                if (request.query.isBlank()) {
                    emptyList()
                } else {
                    configured.filter { it.enabled && it.valid }.mapNotNull { service ->
                        val action = action(service = service, query = request.query) ?: return@mapNotNull null
                        SearchResult(
                            id = "web:${service.id}",
                            title = service.title,
                            subtitle = "",
                            source = source,
                            score = 1,
                            action = action,
                            details = SearchResultDetails.Service(service),
                        )
                    }
                }
            }.onEach { results ->
                val components = results.take(AppGrid.COLUMNS).mapNotNull { (it.action as? ResultAction.CopyAndOpenApp)?.component }.distinct()
                if (components.isNotEmpty()) apps.prepareSearchIcons(components)
            }

        private fun action(
            service: SearchService,
            query: String,
        ): ResultAction? = when (val target = service.destination) {
            is SearchServiceDestination.App -> {
                target.componentId
                    ?.let(ComponentName::unflattenFromString)
                    ?.let { ResultAction.CopyAndOpenApp(component = it, text = query) }
            }

            SearchServiceDestination.ChatGpt -> {
                ResultAction.OpenNativeApp(packageName = "com.openai.chatgpt", text = query)
            }

            is SearchServiceDestination.Url -> {
                val url = target.template.replace("{query}", Uri.encode(query))
                if (target.kind == SearchUrlKind.RUSTORE) {
                    ResultAction.SearchRuStore(url = url, packageName = query.trim().takeIf(AndroidPackageName::matches))
                } else {
                    ResultAction.OpenUrl(url = url)
                }
            }
        }

        private companion object {
            val AndroidPackageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        }
    }
