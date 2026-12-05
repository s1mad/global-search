package com.simad.global_search.data.preferences

import com.simad.global_search.core.settings.LaunchRecord
import com.simad.global_search.core.settings.Usage
import kotlinx.serialization.Serializable

@Serializable
data class SearchActivityHistory(
    val usage: Map<String, Usage> = emptyMap(),
    val history: List<LaunchRecord> = emptyList(),
)
