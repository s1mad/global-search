package com.simad.global_search.feature.search.presentation

import com.simad.global_search.R

enum class SearchMessage(
    @androidx.annotation.StringRes val text: Int,
) {
    SHORTCUT_UNAVAILABLE(R.string.error_shortcut_unavailable),
    NO_BROWSER(R.string.error_no_browser),
    LAUNCH_FAILED(R.string.error_open_result),
}
