package com.simad.global_search.feature.search.model

internal data class SearchLaunchRequest(
    val id: Int,
    val query: String,
    val selectQuery: Boolean,
)

internal class SearchReset(
    private val pristine: Boolean,
    private val clear: () -> Unit,
) {
    fun tryReuse(
        fromLauncher: Boolean,
        keyboardHeight: Int,
        opensSettings: Boolean,
        query: String?,
    ): Boolean {
        if (keyboardHeight <= 0 || opensSettings || !query.isNullOrEmpty()) return false
        if (pristine) return true
        if (!fromLauncher) return false
        clear()
        return true
    }
}
