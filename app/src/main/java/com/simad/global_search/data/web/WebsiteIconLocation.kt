package com.simad.global_search.data.web

import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SearchUrlKind
import com.simad.global_search.core.settings.WebTemplates
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object WebsiteIconLocation {
    fun origin(service: SearchService): HttpUrl? {
        val destination = service.destination as? SearchServiceDestination.Url ?: return null
        if (destination.kind != SearchUrlKind.WEBSITE || SearchServiceCatalog.brandId(destination) != null) return null
        val origin = WebTemplates.iconOrigin(destination.template)?.toString()?.toHttpUrlOrNull() ?: return null
        return origin.takeIf {
            it.host.substringAfterLast('.', "").any(Char::isLetter) && !it.host.endsWith(".localhost")
        }
    }

    fun declaredIcon(
        origin: HttpUrl,
        html: String,
    ): HttpUrl? = linkTag
        .findAll(html)
        .mapNotNull { match ->
            val attributes = attribute.findAll(match.value).associate { part ->
                val key = part.groupValues[1].lowercase()
                val value = part.groupValues
                    .drop(2)
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
                key to value
            }
            val rel = attributes["rel"].orEmpty().lowercase().split(whitespace)
            if ("icon" !in rel && "apple-touch-icon" !in rel) return@mapNotNull null
            val href = attributes["href"] ?: return@mapNotNull null
            origin
                .resolve(href)
                ?.takeIf { candidate ->
                    candidate.isHttps && candidate.host == origin.host && candidate.port == origin.port &&
                        candidate.username.isEmpty() && candidate.password.isEmpty()
                }?.newBuilder()
                ?.query(null)
                ?.fragment(null)
                ?.build()
        }.firstOrNull()

    private val linkTag = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val attribute = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>"']+))""")
    private val whitespace = Regex("\\s+")
}
