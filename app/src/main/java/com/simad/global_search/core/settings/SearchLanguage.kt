package com.simad.global_search.core.settings

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SearchLanguage(
    val tag: String,
    @get:StringRes val title: Int,
) {
    @SerialName("ru")
    RUSSIAN("ru", R.string.language_russian),

    @SerialName("en")
    ENGLISH("en", R.string.language_english),

    @SerialName("system")
    SYSTEM("system", R.string.system_languages),
    ;

    companion object {
        val defaults = entries.toSet()
        val explicitTags = entries.filterNot { it == SYSTEM }.map { it.tag }.toSet()

        fun includes(
            tag: String,
            selection: Set<SearchLanguage>,
        ): Boolean {
            val language = tag.substringBefore('-')
            return selection.any { it != SYSTEM && it.tag == language } ||
                (SYSTEM in selection && language !in explicitTags)
        }
    }
}
