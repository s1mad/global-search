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

    data class App(val componentId: String?) : SearchServiceDestination {
        internal val packageName: String?
            get() = componentId?.takeIf { valid }?.substringBefore('/')

        internal val fullComponentId: String?
            get() {
                val id = componentId ?: return null
                val name = packageName ?: return null
                val activity = id.substringAfter('/')
                return if (activity.startsWith('.')) "$name/$name$activity" else id
            }
    }

    enum class Assistant(
        val packageName: String,
        val website: String,
        val shareText: Boolean,
    ) : SearchServiceDestination {
        CHATGPT("com.openai.chatgpt", "https://chatgpt.com/", shareText = true),
        CLAUDE("com.anthropic.claude", "https://claude.ai/", shareText = false),
    }

    val valid: Boolean
        get() = when (this) {
            is Url -> WebTemplates.isValid(template)
            is App -> componentId?.let { it.indexOf('/') in 1 until it.lastIndex } == true
            is Assistant -> true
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

    internal fun edit(
        displayedTitle: String,
        name: String,
        template: String,
        component: String?,
    ): SearchService {
        val target = destination
        if (target is SearchServiceDestination.App) {
            return copy(destination = target.copy(componentId = component)).normalizedForSearch()
        }
        val enteredName = name.trim()
        val renamed = enteredName != displayedTitle
        return copy(
            title = if (renamed) enteredName else title,
            destination = if (target is SearchServiceDestination.Url) target.copy(template = template) else target,
            localizedTitles = if (renamed) emptyMap() else localizedTitles,
        ).normalizedForSearch()
    }

    internal fun normalizedForSearch(): SearchService {
        if (destination is SearchServiceDestination.App) return withoutAppCustomTitle().copy(enabled = true)
        return copy(
            enabled = true,
            title = title.trim().take(MAX_TITLE_LENGTH),
            destination = when (val target = destination) {
                is SearchServiceDestination.Url -> target.copy(template = target.template.trim().take(MAX_TEMPLATE_LENGTH))
                else -> target
            },
        )
    }

    internal fun withoutAppCustomTitle(): SearchService {
        val packageName = (destination as? SearchServiceDestination.App)?.packageName ?: return this
        return copy(title = packageName, localizedTitles = emptyMap())
    }

    val valid: Boolean
        get() = destination.valid && (destination is SearchServiceDestination.App || title.isNotBlank())

    internal companion object {
        const val MAX_TITLE_LENGTH = 80
        const val MAX_TEMPLATE_LENGTH = 2048
    }
}

@Serializable
private enum class StoredHandoff { URL, PLAY_STORE, RUSTORE, CHATGPT, COPY_AND_OPEN_APP, CLAUDE }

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
        val service = value.withoutAppCustomTitle()
        val target = service.destination
        val handoff = when (target) {
            SearchServiceDestination.Assistant.CHATGPT -> StoredHandoff.CHATGPT

            SearchServiceDestination.Assistant.CLAUDE -> StoredHandoff.CLAUDE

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
                id = service.id,
                title = service.title,
                template = (target as? SearchServiceDestination.Url)?.template.orEmpty(),
                handoff = handoff,
                badge = service.badge,
                enabled = service.enabled,
                localizedTitles = service.localizedTitles,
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
            StoredHandoff.CHATGPT -> SearchServiceDestination.Assistant.CHATGPT
            StoredHandoff.CLAUDE -> SearchServiceDestination.Assistant.CLAUDE
            StoredHandoff.COPY_AND_OPEN_APP -> SearchServiceDestination.App(componentId = saved.appComponent)
        }
        return SearchService(
            id = saved.id,
            title = saved.title,
            destination = destination,
            badge = saved.badge,
            enabled = saved.enabled,
            localizedTitles = saved.localizedTitles,
        ).withoutAppCustomTitle()
    }
}
