package com.simad.global_search.core.settings

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

enum class SearchUrlKind { WEBSITE, PLAY_STORE, RUSTORE }

sealed interface SearchServiceDestination {
    data class Url(
        val template: String,
        val kind: SearchUrlKind = SearchUrlKind.WEBSITE,
    ) : SearchServiceDestination

    data class App(val componentId: String?) : SearchServiceDestination

    data object ChatGpt : SearchServiceDestination

    val valid: Boolean
        get() = when (this) {
            is Url -> WebTemplates.isValid(template)
            is App -> componentId?.let { it.indexOf('/') in 1 until it.lastIndex } == true
            ChatGpt -> true
        }
}

@Serializable(with = SearchServiceSerializer::class)
data class SearchService(
    val id: String,
    val title: String,
    val destination: SearchServiceDestination,
    val badge: String? = null,
    val enabled: Boolean = false,
    val localizedTitles: Map<String, String> = emptyMap(),
) {
    fun titleFor(language: String): String = localizedTitles[language] ?: title

    val valid: Boolean
        get() = title.isNotBlank() && destination.valid
}

@Serializable
private enum class StoredHandoff { URL, PLAY_STORE, RUSTORE, CHATGPT, COPY_AND_OPEN_APP }

@Serializable
private data class StoredSearchService(
    val id: String,
    val title: String,
    val template: String = "",
    val handoff: StoredHandoff = StoredHandoff.URL,
    val badge: String? = null,
    val enabled: Boolean = false,
    val localizedTitles: Map<String, String> = emptyMap(),
    val appComponent: String? = null,
)

internal object SearchServiceSerializer : KSerializer<SearchService> {
    private val delegate = StoredSearchService.serializer()
    override val descriptor = delegate.descriptor

    override fun serialize(
        encoder: Encoder,
        value: SearchService,
    ) {
        val target = value.destination
        val handoff = when (target) {
            SearchServiceDestination.ChatGpt -> StoredHandoff.CHATGPT

            is SearchServiceDestination.App -> StoredHandoff.COPY_AND_OPEN_APP

            is SearchServiceDestination.Url -> when (target.kind) {
                SearchUrlKind.WEBSITE -> StoredHandoff.URL
                SearchUrlKind.PLAY_STORE -> StoredHandoff.PLAY_STORE
                SearchUrlKind.RUSTORE -> StoredHandoff.RUSTORE
            }
        }
        encoder.encodeSerializableValue(
            serializer = delegate,
            value = StoredSearchService(
                id = value.id,
                title = value.title,
                template = (target as? SearchServiceDestination.Url)?.template.orEmpty(),
                handoff = handoff,
                badge = value.badge,
                enabled = value.enabled,
                localizedTitles = value.localizedTitles,
                appComponent = (target as? SearchServiceDestination.App)?.componentId,
            ),
        )
    }

    override fun deserialize(decoder: Decoder): SearchService {
        val saved = decoder.decodeSerializableValue(delegate)
        val destination = when (saved.handoff) {
            StoredHandoff.URL -> SearchServiceDestination.Url(template = saved.template)
            StoredHandoff.PLAY_STORE -> SearchServiceDestination.Url(template = saved.template, kind = SearchUrlKind.PLAY_STORE)
            StoredHandoff.RUSTORE -> SearchServiceDestination.Url(template = saved.template, kind = SearchUrlKind.RUSTORE)
            StoredHandoff.CHATGPT -> SearchServiceDestination.ChatGpt
            StoredHandoff.COPY_AND_OPEN_APP -> SearchServiceDestination.App(componentId = saved.appComponent)
        }
        return SearchService(
            id = saved.id,
            title = saved.title,
            destination = destination,
            badge = saved.badge,
            enabled = saved.enabled,
            localizedTitles = saved.localizedTitles,
        )
    }
}
