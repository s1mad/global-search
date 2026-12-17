package com.simad.global_search.feature.search.providers.sms

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.sms.SmsRepository
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal class SmsSearchProvider
    @Inject
    constructor(
        private val repository: SmsRepository,
    ) : SearchProvider {
        override val source = SearchSource.SMS

        override fun search(request: SearchRequest): Flow<List<SearchResult>> = updates(request).map { it.results }

        override fun updates(request: SearchRequest): Flow<SearchProviderUpdate> = repository.search(request.query).map { response ->
            SearchProviderUpdate(
                results = response.messages.map { message ->
                    SearchResult(
                        id = "sms:${message.id}",
                        title = message.contactName ?: message.address,
                        subtitle = message.excerpt,
                        source = source,
                        score = 1,
                        action = ResultAction.OpenSmsConversation(address = message.address, messageId = message.id),
                        details = SearchResultDetails.Sms(message.timestamp, message.contactName, message.matches),
                    )
                },
                indexIssue = response.issue,
            )
        }
    }
