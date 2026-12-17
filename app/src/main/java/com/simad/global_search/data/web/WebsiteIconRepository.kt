package com.simad.global_search.data.web

import android.graphics.Bitmap
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl
import javax.inject.Inject
import javax.inject.Singleton

fun interface WebsiteArtwork {
    fun observe(): StateFlow<Map<SearchServiceDestination, Bitmap>>
}

@Singleton
internal class WebsiteIconRepository
    @Inject
    constructor(
        preferences: PreferencesRepository,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher dispatcher: CoroutineDispatcher,
        storage: WebsiteIconStorage,
    ) : WebsiteArtwork {
        private val icons = trackWebsiteIcons(
            preferences = preferences.state,
            retryMillis = 30 * 60 * 1000L,
            readCache = storage::read,
            fetch = storage::fetch,
        ).flowOn(dispatcher).stateIn(scope, SharingStarted.Eagerly, emptyMap())

        override fun observe(): StateFlow<Map<SearchServiceDestination, Bitmap>> = icons
    }

private data class WebsiteIconConfiguration(
    val originsByDestination: Map<SearchServiceDestination, HttpUrl> = emptyMap(),
    val downloadOrigins: Set<HttpUrl> = emptySet(),
) {
    companion object {
        fun from(preferences: SearchPreferences): WebsiteIconConfiguration {
            val active = preferences.searchServices.asReversed().iconOrigins()
            val archived = preferences.previousSearchServices.iconOrigins()
            return WebsiteIconConfiguration(
                originsByDestination = active + archived,
                downloadOrigins = if (SearchSource.WEB in preferences.enabled) active.values.toSet() else emptySet(),
            )
        }

        private fun List<SearchService>.iconOrigins(): Map<SearchServiceDestination, HttpUrl> = mapNotNull { service ->
            WebsiteIconLocation.origin(service)?.let { service.destination to it }
        }.toMap()
    }
}

private data class WebsiteIconWorker(
    val canDownload: MutableStateFlow<Boolean>,
    val job: Job,
)

internal fun <T : Any> trackWebsiteIcons(
    preferences: Flow<SearchPreferences>,
    retryMillis: Long,
    readCache: suspend (HttpUrl) -> T?,
    fetch: suspend (HttpUrl) -> T?,
): Flow<Map<SearchServiceDestination, T>> = channelFlow {
    val configuration = MutableStateFlow(WebsiteIconConfiguration())
    val loaded = MutableStateFlow(emptyMap<HttpUrl, T>())
    val workers = mutableMapOf<HttpUrl, WebsiteIconWorker>()
    val permits = Semaphore(2)

    launch {
        combine(configuration, loaded) { configured, icons ->
            configured.originsByDestination
                .mapNotNull { (destination, origin) ->
                    icons[origin]?.let { destination to it }
                }.toMap()
        }.distinctUntilChanged().collect { send(it) }
    }

    preferences.map(WebsiteIconConfiguration::from).distinctUntilChanged().collect { configured ->
        val origins = configured.originsByDestination.values.toSet()
        (workers.keys - origins).forEach { origin -> workers.remove(origin)?.job?.cancelAndJoin() }
        loaded.update { icons -> icons.filterKeys { it in origins } }
        configuration.value = configured

        origins.forEach { origin ->
            val canDownload = origin in configured.downloadOrigins
            val worker = workers.getOrPut(origin) {
                val enabled = MutableStateFlow(canDownload)
                val job = launch {
                    val cached = permits.withPermit { readCache(origin) }
                    currentCoroutineContext().ensureActive()
                    if (cached != null) {
                        loaded.update { it + (origin to cached) }
                        return@launch
                    }
                    enabled.collectLatest { allowed ->
                        if (!allowed || loaded.value.containsKey(origin)) return@collectLatest
                        while (true) {
                            val icon = permits.withPermit { fetch(origin) }
                            currentCoroutineContext().ensureActive()
                            if (icon != null) {
                                loaded.update { it + (origin to icon) }
                                return@collectLatest
                            }
                            delay(retryMillis)
                        }
                    }
                }
                WebsiteIconWorker(enabled, job)
            }
            worker.canDownload.value = canDownload
        }
    }
}
