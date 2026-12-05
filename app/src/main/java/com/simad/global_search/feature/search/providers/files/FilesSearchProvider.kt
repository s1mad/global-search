package com.simad.global_search.feature.search.providers.files

import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.files.FilesRepository
import com.simad.global_search.data.files.IndexedFile
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class FilesSearchProvider
    @Inject
    constructor(
        private val repository: FilesRepository,
        private val clock: Clock,
    ) : SearchProvider {
        override val source = SearchSource.FILES

        override fun search(request: SearchRequest): Flow<List<SearchResult>> = updates(request).map { it.results }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun updates(request: SearchRequest): Flow<SearchProviderUpdate> {
            if (request.query.isBlank()) return flowOf(SearchProviderUpdate(emptyList()))
            val zone = ZoneId.systemDefault()
            val filter = FileQuery.parse(query = request.query, today = LocalDate.now(clock.withZone(zone)))
            val term = SearchNormalizer.normalize(filter.text)
            val shortUnscoped = request.sourceFilter == null && term.normalized.length in 1..2
            val hasFileFilter = filter.type != null || filter.extension != null || filter.changed != null
            if (term.normalized.isBlank() && !hasFileFilter) return flowOf(SearchProviderUpdate(emptyList()))
            return repository.index
                .mapLatest { index ->
                    val entries = index.batches.asSequence().flatten()
                    val ranked = mutableListOf<RankedFile>()
                    for (file in entries) {
                        currentCoroutineContext().ensureActive()
                        if (!filter.matches(file.name, file.category, file.modified, zone)) continue
                        val contentMatch = index.access.readContents && !shortUnscoped && term.normalized.length >= 2 &&
                            file.contentTerms.contains(term.normalized)
                        val score = when {
                            term.normalized.isBlank() -> 1

                            shortUnscoped -> shortFilenameScore(file.name, term)

                            else -> maxOf(
                                SearchRanker.score(document = file.document, query = term, options = request.options),
                                if (contentMatch) 450 else 0,
                            )
                        }
                        if (score > 0) ranked.add(RankedFile(file, score, contentMatch))
                    }
                    ranked.sortWith(compareByDescending<RankedFile> { it.score }.thenByDescending { it.file.modified ?: 0 }.thenByDescending { it.file.id })
                    val results = ranked.map { (file, score, contentMatch) ->
                        currentCoroutineContext().ensureActive()
                        val action = if (file.root == null) {
                            ResultAction.OpenSharedFile(path = requireNotNull(file.uri.path), mime = file.mime)
                        } else {
                            ResultAction.OpenDocument(uri = file.uri.toString(), mime = file.mime, root = file.root)
                        }
                        SearchResult(
                            id = "file:${file.id}",
                            title = file.name,
                            subtitle = file.mime,
                            source = source,
                            score = score,
                            action = action,
                            details = SearchResultDetails.File(
                                category = file.category,
                                excerpt = file.content.takeIf { contentMatch && it.isNotBlank() }?.let {
                                    SearchResultDetails.FileExcerpt(content = it, query = filter.text)
                                },
                            ),
                        )
                    }
                    SearchProviderUpdate(results, indexGeneration = index.generation)
                }.onStart {
                    if (request.sourceFilter == null && !shortUnscoped && !hasFileFilter && term.normalized.isNotBlank() &&
                        repository.index.value.access.mode == FileAccessMode.SHARED_STORAGE
                    ) {
                        delay(SHARED_SEARCH_IDLE_MILLIS)
                    }
                }
        }

        private companion object {
            const val SHARED_SEARCH_IDLE_MILLIS = 150L
        }

        private data class RankedFile(
            val file: IndexedFile,
            val score: Int,
            val contentMatch: Boolean,
        )
    }
