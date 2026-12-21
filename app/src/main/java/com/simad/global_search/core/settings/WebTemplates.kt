package com.simad.global_search.core.settings

import java.net.URI
import java.net.URISyntaxException

object WebTemplates {
    internal enum class Error { LENGTH, SCHEME, HOST, CREDENTIALS, QUERY, SYNTAX, SPACES }

    internal data class Problem(
        val error: Error,
        val correction: String? = null,
    )

    fun isValid(value: String): Boolean = problem(value) == null

    internal fun problem(value: String): Problem? {
        if (value.length > SearchService.MAX_TEMPLATE_LENGTH) return Problem(Error.LENGTH)
        if (!value.startsWith("https://") && !value.startsWith("http://")) return Problem(Error.SCHEME)
        val authority = value.substringAfter("://").takeWhile { it !in "/?#" }
        if (authority.isBlank() || ' ' in authority) return Problem(Error.HOST)
        if ("{query}" !in value) return Problem(Error.QUERY)
        if (' ' in value) {
            if (' ' in value.substringAfter('#', "") || "{query}" in authority) return Problem(Error.SYNTAX)
            val corrected = value.replace(" ", "%20")
            return problem(corrected) ?: Problem(Error.SPACES, corrected)
        }
        val uri = try {
            searchUri(value)
        } catch (_: URISyntaxException) {
            return Problem(Error.SYNTAX)
        }
        return when {
            uri.rawUserInfo != null -> Problem(Error.CREDENTIALS)
            uri.host.isNullOrBlank() -> Problem(Error.HOST)
            else -> null
        }
    }

    internal fun iconOrigin(value: String): URI? {
        if (!value.startsWith("https://") || !isValid(value)) return null
        val uri = searchUri(value)
        if (value.substringAfter("https://").takeWhile { it !in "/?#" }.contains("{query}")) return null
        return runCatching { URI("https", null, uri.host.lowercase(), uri.port, "/", null, null) }.getOrNull()
    }

    private fun searchUri(value: String): URI = URI(value.replace("{query}", "test"))
}
