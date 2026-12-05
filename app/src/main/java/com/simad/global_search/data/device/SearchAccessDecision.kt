package com.simad.global_search.data.device

enum class SearchAccessDecision {
    Granted,
    Denied,
    ;

    internal companion object {
        fun fromStoredValue(value: String?): SearchAccessDecision? = when (value) {
            Granted.name -> Granted
            Denied.name, "SettingsRequired" -> Denied
            else -> null
        }
    }
}

internal fun SearchAccessDecision?.afterAccessCheck(granted: Boolean): SearchAccessDecision? = when {
    granted -> SearchAccessDecision.Granted
    this == SearchAccessDecision.Granted -> null
    else -> this
}
