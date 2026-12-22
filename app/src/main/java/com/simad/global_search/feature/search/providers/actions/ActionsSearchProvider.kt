package com.simad.global_search.feature.search.providers.actions

import android.content.Context
import android.provider.AlarmClock
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.contacts.ContactsRepository
import com.simad.global_search.feature.search.execution.externalIntent
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.providers.contacts.ContactNameSearch
import com.simad.global_search.feature.search.providers.contacts.MessageContactQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ActionsSearchProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val contacts: ContactsRepository,
    ) : SearchProvider {
        override val source = SearchSource.ACTIONS
        private val alarm by lazy {
            SearchDocument.create(
                id = "alarm",
                labels = listOf(
                    "Alarm",
                    "Будильник",
                    "Clock",
                    "Часы",
                ),
            )
        }
        private val minuteUnit = "(?:min|mins|minutes?|мин(?:ут[ауы]?)?)"
        private val timer = Regex(
            """^(?:(?:timer|таймер)\s+(\d{1,4})(?:\s*$minuteUnit)?|(\d{1,4})\s*$minuteUnit)\.?$""",
            RegexOption.IGNORE_CASE,
        )
        private val map = Regex(
            "^(?:map|maps|карта|карты)\\s+(.+)$",
            RegexOption.IGNORE_CASE,
        )
        private val dial = Regex(
            "^(?:call|dial|позвонить|набрать)\\s+([+\\d ()-]{3,30})$",
            RegexOption.IGNORE_CASE,
        )
        private val callName = Regex(
            "^(?:call|позвонить)\\s+(.+)$",
            RegexOption.IGNORE_CASE,
        )

        override fun search(request: SearchRequest) = contacts.contacts.map { indexedContacts ->
            if (request.query.isBlank()) return@map emptyList()
            val searchContext = currentCoroutineContext()
            val results = mutableListOf<SearchResult>()

            fun add(
                id: String,
                title: String,
                subtitle: String,
                score: Int,
                action: ResultAction,
            ) {
                searchContext.ensureActive()
                if (action.externalIntent()?.resolveActivity(context.packageManager) != null) {
                    results += SearchResult(
                        id = "action:$id",
                        title = title,
                        subtitle = subtitle,
                        source = source,
                        score = score,
                        action = action,
                    )
                }
            }
            val alarmScore = SearchRanker.score(
                document = alarm,
                query = request.term,
                options = request.options,
            )
            if (alarmScore > 0) {
                add(
                    "alarm",
                    context.getString(R.string.action_open_alarms),
                    "",
                    alarmScore,
                    ResultAction.OpenSystemScreen(action = AlarmClock.ACTION_SHOW_ALARMS),
                )
            }
            timer.matchEntire(request.query.trim())?.let { match ->
                val minutes = match.groupValues[1].ifEmpty { match.groupValues[2] }.toIntOrNull()
                if (minutes != null && minutes in 1..1440) {
                    add(
                        "timer",
                        context.getString(
                            R.string.action_timer,
                            minutes,
                        ),
                        "",
                        9000,
                        ResultAction.SetTimer(seconds = minutes * 60),
                    )
                }
            }
            map.matchEntire(request.query.trim())?.let { match ->
                val place = match.groupValues[1].take(256)
                add(
                    "map",
                    context.getString(R.string.action_open_map),
                    place,
                    9000,
                    ResultAction.ShowPlace(query = place),
                )
            }
            dial.matchEntire(request.query.trim())?.let { match ->
                val phone = match.groupValues[1].filter { it.isDigit() || it == '+' }
                add(
                    "dial",
                    context.getString(R.string.action_dial_number),
                    phone,
                    9000,
                    ResultAction.Dial(numbers = listOf(phone)),
                )
            }
            callName.matchEntire(request.query.trim())?.let { match ->
                val name = match.groupValues[1]
                if (contacts.hasPermission() && name.any { it.isLetter() }) {
                    val names = ContactNameSearch(queries = MessageContactQuery.names(name), options = request.options)
                    indexedContacts
                        .mapNotNull { contact ->
                            searchContext.ensureActive()
                            val number = contact.number ?: return@mapNotNull null
                            val score = names.score(contact.document)
                            if (score == 0) null else Triple(contact, number, score)
                        }.sortedByDescending { it.third }
                        .take(10)
                        .forEach { (contact, number, score) ->
                            add(
                                "call:${contact.id}",
                                context.getString(
                                    R.string.action_call_contact,
                                    contact.name,
                                ),
                                number,
                                score,
                                ResultAction.Dial(numbers = listOf(number), requiresAccess = true),
                            )
                        }
                }
            }
            results.sortedByDescending { it.score }
        }
    }
