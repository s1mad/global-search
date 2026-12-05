package com.simad.global_search.core.settings

import kotlinx.serialization.Serializable

@Serializable
data class LaunchRecord(
    val id: String,
    val title: String,
    val query: String,
    val time: Long,
)
