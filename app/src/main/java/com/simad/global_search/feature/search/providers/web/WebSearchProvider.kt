package com.simad.global_search.feature.search.providers.web

import android.content.ComponentName
import android.net.Uri
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SearchUrlKind
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class WebSearchProvider
    @Inject
    constructor(
        preferences: PreferencesRepository,
    ) : SearchProvider {
        override val source = SearchSource.WEB

        private val services = preferences.state.map { it.searchServices }.distinctUntilChanged()

        override fun search(request: SearchRequest) = services
            .map { configured ->
                if (request.query.isBlank()) {
                    emptyList()
                } else {
                    configured.mapNotNull { service ->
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
            }

        private fun action(
            service: SearchService,
            query: String,
        ): ResultAction? = when (service.destination) {
            is SearchServiceDestination.App -> {
                service.destination.componentId
                    ?.let(ComponentName::unflattenFromString)
                    ?.let { ResultAction.CopyAndOpenApp(component = it, text = query) }
            }

            is SearchServiceDestination.Assistant -> {
                ResultAction.OpenAssistant(assistant = service.destination, text = query)
            }

            is SearchServiceDestination.Url -> {
                val url = service.destination.template.replace("{query}", Uri.encode(query))
                when (service.destination.kind) {
                    SearchUrlKind.RUSTORE -> ResultAction.SearchRuStore(url = url, packageName = query.trim().takeIf(AndroidPackageName::matches))
                    SearchUrlKind.PLAY_STORE -> ResultAction.OpenUrl(url = url, preferredPackage = "com.android.vending".takeIf { Uri.parse(url).host == "play.google.com" })
                    SearchUrlKind.WEBSITE -> ResultAction.OpenUrl(url = url)
                }
            }
        }

        private companion object {
            val AndroidPackageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        }
    }
