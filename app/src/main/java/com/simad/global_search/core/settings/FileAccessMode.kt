package com.simad.global_search.core.settings

import kotlinx.serialization.Serializable

@Serializable
enum class FileAccessMode {
    FOLDERS,
    SHARED_STORAGE,
}
