package com.simad.global_search.feature.search.presentation

import com.simad.global_search.R

enum class SearchMessage(
    @androidx.annotation.StringRes val text: Int,
) {
    CHATGPT_MISSING(R.string.error_chatgpt_missing),
    SHORTCUT_UNAVAILABLE(R.string.error_shortcut_unavailable),
    LAUNCH_FAILED(R.string.error_open_result),
}
