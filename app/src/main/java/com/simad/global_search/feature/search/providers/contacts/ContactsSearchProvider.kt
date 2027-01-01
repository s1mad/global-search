package com.simad.global_search.feature.search.providers.contacts

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.contacts.ContactsRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import javax.inject.Inject

class ContactsSearchProvider
    @Inject
    constructor(
        private val repository: ContactsRepository,
        private val preferences: PreferencesRepository,
    ) : SearchProvider {
        override val source = SearchSource.CONTACTS

        override fun search(request: SearchRequest): Flow<List<SearchResult>> = combine(
            repository.contacts,
            preferences.state.map { it.contactActions to it.contactMessengers }.distinctUntilChanged(),
        ) { entries, (actionsEnabled, messengers) ->
            if (request.query.isBlank()) return@combine emptyList()
            val target = if (actionsEnabled) MessageContactQuery.target(request.query) else null
            val literal = when {
                target != null -> ContactNumber.from(display = target)
                actionsEnabled -> ContactNumber.from(display = request.query)?.takeIf(ContactNumber::isPhoneQuery)
                else -> null
            }
            val literalResult = literal?.let { number ->
                SearchResult(
                    id = "contact:literal:${number.dial}",
                    title = number.display,
                    subtitle = "",
                    source = source,
                    score = 9000,
                    action = ResultAction.ContactMenu(
                        numbers = listOf(number),
                        messagesOnly = target != null,
                        requiresAccess = false,
                        messengers = messengers,
                    ),
                )
            }
            if (!repository.hasPermission()) return@combine listOfNotNull(literalResult)
            val names = ContactNameSearch(
                queries = if (target == null) listOf(request.term) else MessageContactQuery.names(target),
                options = request.options,
            )
            val matches = entries
                .groupBy { it.contactId }
                .mapNotNull { (id, entries) ->
                    currentCoroutineContext().ensureActive()
                    val ranked = entries
                        .map { contact ->
                            contact to names.score(contact.document)
                        }.sortedByDescending { it.second }
                    val (best, score) = ranked.first()
                    if (score <= 0) return@mapNotNull null
                    val rawNumbers = ranked.mapNotNull { it.first.number }.distinct()
                    val numbers = ranked
                        .mapNotNull { (contact) ->
                            contact.number?.let { ContactNumber.from(display = it, normalized = contact.normalizedNumber) }
                        }.distinctBy { it.international ?: it.dial }
                    if (target != null && numbers.isEmpty()) return@mapNotNull null
                    val action = when {
                        actionsEnabled && numbers.isNotEmpty() -> {
                            ResultAction.ContactMenu(numbers = numbers, messagesOnly = target != null, messengers = messengers)
                        }

                        rawNumbers.isEmpty() -> {
                            ResultAction.OpenContact(id, best.lookupKey)
                        }

                        else -> {
                            ResultAction.Dial(numbers = rawNumbers, requiresAccess = true, showMenu = true)
                        }
                    }
                    SearchResult(
                        id = "contact:$id",
                        title = best.name,
                        subtitle = rawNumbers.singleOrNull().orEmpty(),
                        source = source,
                        score = score + if (target == null) 0 else 9000,
                        action = action,
                    )
                }.sortedByDescending { it.score }
            matches.ifEmpty { listOfNotNull(literalResult) }
        }
    }

private fun ContactNumber.isPhoneQuery(): Boolean {
    if (display.first() !in "+(0123456789") return false
    val count = dial.count(Char::isDigit)
    return count in 7..15
}
