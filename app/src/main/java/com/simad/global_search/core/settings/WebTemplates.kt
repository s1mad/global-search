package com.simad.global_search.core.settings

import java.net.URI

object WebTemplates {
    fun isValid(value: String): Boolean = searchUri(value) != null

    internal fun iconOrigin(value: String): URI? {
        val uri = searchUri(value) ?: return null
        if (value.substringAfter("https://").takeWhile { it !in "/?#" }.contains("{query}")) return null
        return runCatching { URI("https", null, uri.host.lowercase(), uri.port, "/", null, null) }.getOrNull()
    }

    private fun searchUri(value: String): URI? = runCatching {
        if (!value.contains("{query}")) return null
        URI(value.replace("{query}", "test")).takeIf {
            it.scheme == "https" && !it.host.isNullOrBlank() && it.rawUserInfo == null
        }
    }.getOrNull()
}
