package com.simad.global_search.feature.search.model

internal data class SearchLaunchRequest(
    val id: Int,
    val query: String,
    val selectQuery: Boolean,
)

internal class SearchReset(
    val pristine: Boolean,
    private val replace: (String, Boolean) -> Unit,
) {
    fun tryReuse(
        keyboardHeight: Int,
        opensSettings: Boolean,
        query: String?,
        visible: Boolean = false,
        select: Boolean = false,
    ): Boolean {
        if (keyboardHeight <= 0 || opensSettings) return false
        if (!query.isNullOrEmpty()) {
            if (!visible) return false
            replace(query, select)
            return true
        }
        if (pristine) return true
        if (!visible) return false
        replace("", false)
        return true
    }
}
