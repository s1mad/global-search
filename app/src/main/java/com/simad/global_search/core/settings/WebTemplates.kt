package com.simad.global_search.core.settings

object WebTemplates {
    fun isValid(value: String): Boolean = try {
        val uri = java.net.URI(
            value.replace(
                "{query}",
                "test",
            ),
        )
        value.contains("{query}") && uri.scheme == "https" && !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null
    } catch (_: Exception) {
        false
    }
}
