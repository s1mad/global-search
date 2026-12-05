package com.simad.global_search.feature.search.providers.apps

import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.search.SearchVocabulary
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.LaunchRecord
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.Usage
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.apps.AppsRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.SearchActivityHistory
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.CpuDispatcher
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

private data class IndexedApp(
    val entry: AppEntry,
    val document: SearchDocument,
)

@Singleton
class AppsSearchProvider
    @Inject
    constructor(
        private val apps: AppsRepository,
        private val preferences: PreferencesRepository,
        @ApplicationScope private val scope: CoroutineScope,
        @CpuDispatcher private val dispatcher: CoroutineDispatcher,
        private val timeSource: Clock,
        firstDraw: InitialDraw,
    ) : SearchProvider {
        override val source = SearchSource.APPS
        private val indexRequested = CompletableDeferred<Unit>()

        init {
            scope.launch {
                firstDraw.await()
                indexRequested.complete(Unit)
            }
        }

        private val indexed = combine(
            apps.apps,
            preferences.state.map { it.languages to it.aliases }.distinctUntilChanged(),
        ) {
            entries,
            options,
            ->
            entries.map { app ->
                val labels = listOf(app.label) +
                    app.localeLabels
                        .filter { (tag, _) ->
                            SearchLanguage.includes(tag = tag, selection = options.first)
                        }.values
                IndexedApp(
                    entry = app,
                    document = SearchDocument.create(
                        id = app.component.flattenToString(),
                        labels = labels,
                        aliases = SearchVocabulary.aliases(labels) +
                            options.second[app.component.packageName].orEmpty(),
                        packageName = app.component.packageName,
                        includeEnglishPronunciation = true,
                    ),
                )
            }
        }.onStart {
            indexRequested.await()
            apps.awaitInitialCatalog()
        }.flowOn(dispatcher)
            .stateIn<List<IndexedApp>?>(
                scope,
                SharingStarted.Eagerly,
                null,
            )

        private data class RankingOptions(
            val usageRanking: Boolean,
            val usage: Map<String, Usage>,
            val historyEnabled: Boolean,
            val history: List<LaunchRecord>,
        )

        private fun SearchPreferences.rankingOptions(activity: SearchActivityHistory) = RankingOptions(
            usageRanking = usageRanking,
            usage = activity.usage,
            historyEnabled = historyEnabled,
            history = activity.history,
        )

        private val ranking = combine(preferences.state, preferences.activity) { settings, activity ->
            settings.rankingOptions(activity)
        }.distinctUntilChanged()

        override fun search(request: SearchRequest): Flow<List<SearchResult>> = if (request.query.isBlank()) homeResults() else queryResults(request)

        private fun homeResults() = flow {
            apps.awaitInitialCatalog()
            combine(apps.apps, ranking) { entries, prefs ->
                rank(entries, prefs, home = true, app = { it }, score = { 1 })
            }.distinctUntilChanged().collect { results ->
                apps.prepareStartupIcons(previewComponents(results))
                emit(results)
            }
        }.flowOn(dispatcher)

        private fun queryResults(request: SearchRequest) = flow {
            indexRequested.complete(Unit)
            val initial = (indexed.value ?: indexed.filterNotNull().first()) to
                preferences.state.value.rankingOptions(preferences.activity.value)
            emit(
                rankQuery(
                    initial.first,
                    initial.second,
                    request,
                ),
            )
            combine(
                indexed.filterNotNull(),
                ranking,
            ) { entries, options -> entries to options }
                .distinctUntilChanged()
                .dropWhile { it == initial }
                .collect { (entries, options) ->
                    emit(
                        rankQuery(
                            entries,
                            options,
                            request,
                        ),
                    )
                }
        }.onEach { results -> apps.prepareSearchIcons(previewComponents(results)) }.flowOn(dispatcher)

        private fun previewComponents(results: List<SearchResult>) = results
            .take(AppGrid.resultLimit(rows = preferences.state.value.appRows))
            .map { (it.action as ResultAction.LaunchApp).component }

        private suspend fun rankQuery(
            entries: List<IndexedApp>,
            prefs: RankingOptions,
            request: SearchRequest,
        ): List<SearchResult> = rank(entries, prefs, home = false, app = { it.entry }) {
            SearchRanker.score(
                document = it.document,
                query = request.term,
                options = request.options,
            )
        }

        private suspend fun <T> rank(
            entries: List<T>,
            prefs: RankingOptions,
            home: Boolean,
            app: (T) -> AppEntry,
            score: (T) -> Int,
        ): List<SearchResult> {
            val now = timeSource.millis()
            val recents = if (home && prefs.historyEnabled) {
                prefs.history
                    .mapIndexed { index, record ->
                        record.id to
                            (50 - index)
                    }.toMap()
            } else {
                emptyMap()
            }
            return entries
                .mapNotNull { entry ->
                    currentCoroutineContext().ensureActive()
                    val base = score(entry)
                    if (base == 0) return@mapNotNull null
                    val app = app(entry)
                    val id = app.component.flattenToString()
                    val usage = if (prefs.usageRanking) {
                        UsageRanking.boost(
                            usage = prefs.usage[id],
                            now = now,
                        )
                    } else {
                        0
                    }
                    val recent = recents[id] ?: 0
                    SearchResult(
                        id = id,
                        title = app.label,
                        subtitle = app.localeLabels.values
                            .firstOrNull { it != app.label }
                            .orEmpty(),
                        source = source,
                        score = base + usage + recent,
                        action = ResultAction.LaunchApp(app.component),
                    )
                }.sortedWith(compareByDescending<SearchResult> { it.score }.thenBy { it.title })
        }
    }
