package com.simad.global_search.feature.search.providers.settings

import android.content.Context
import android.content.res.Configuration
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.feature.search.execution.externalIntent
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flow
import java.util.Locale
import javax.inject.Inject

class SettingsSearchProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : SearchProvider {
        override val source = SearchSource.SETTINGS
        private val entries = systemSettings

        private val localizedContexts by lazy {
            listOf(
                Locale.ENGLISH,
                Locale.forLanguageTag("ru"),
            ).map { locale ->
                context.createConfigurationContext(
                    Configuration(context.resources.configuration).apply { setLocale(locale) },
                )
            }
        }

        private val documents by lazy {
            entries.associate { entry ->
                entry.id to
                    SearchDocument.create(
                        id = entry.id,
                        labels = localizedContexts.map { it.getString(entry.title) },
                        aliases = entry.aliases,
                    )
            }
        }
        private val appEntries by lazy {
            SettingsCatalog.searchItems(supportsSharedStorage = SharedStorageAccess.canRequest(context)).associateWith { entry ->
                SearchDocument.create(
                    id = entry.item.id,
                    labels = localizedContexts.map { entry.title(it) },
                    aliases = entry.aliases,
                )
            }
        }

        override fun search(request: SearchRequest) = flow {
            val results = if (request.query.isBlank()) {
                if (request.showSettingsOnHome && request.sourceFilter == null) {
                    listOf(appSettingResult(setting = SettingsCatalog.home, score = 0))
                } else {
                    emptyList()
                }
            } else {
                val searchContext = currentCoroutineContext()
                val systemResults = entries.mapNotNull { entry ->
                    searchContext.ensureActive()
                    val score = SearchRanker.score(
                        document = documents.getValue(entry.id),
                        query = request.term,
                        options = request.options,
                    )
                    if (score == 0) return@mapNotNull null
                    val action = ResultAction.OpenSystemScreen(action = entry.action)
                    searchContext.ensureActive()
                    if (action.externalIntent()?.resolveActivity(context.packageManager) == null) {
                        null
                    } else {
                        SearchResult(
                            id = "setting:${entry.id}",
                            title = context.getString(entry.title),
                            subtitle = context.getString(R.string.android_settings_path),
                            source = source,
                            score = score,
                            action = action,
                        )
                    }
                }
                searchContext.ensureActive()
                val appResults = appEntries.mapNotNull { (setting, document) ->
                    searchContext.ensureActive()
                    val score = SearchRanker.score(
                        document = document,
                        query = request.term,
                        options = request.options,
                    )
                    if (score == 0) {
                        null
                    } else {
                        appSettingResult(setting = setting, score = score)
                    }
                }
                (systemResults + appResults).sortedByDescending { it.score }.take(12)
            }
            emit(results)
        }

        private fun appSettingResult(
            setting: SettingsCatalog.SearchItem,
            score: Int,
        ) = SearchResult(
            id = "app_setting:${setting.item.id}",
            title = setting.title(context),
            subtitle = if (setting == SettingsCatalog.home) "" else context.getString(R.string.settings_result_type),
            source = source,
            score = score,
            action = OpenAppSetting(setting.item.id),
        )
    }
