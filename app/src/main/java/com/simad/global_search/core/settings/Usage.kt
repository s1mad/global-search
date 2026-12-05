package com.simad.global_search.core.settings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Usage(
    val count: Int,
    @SerialName("last") val lastLaunch: Long,
)
