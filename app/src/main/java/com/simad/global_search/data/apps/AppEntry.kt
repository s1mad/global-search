package com.simad.global_search.data.apps

import android.content.ComponentName

data class AppEntry(
    val component: ComponentName,
    val label: String,
    val localeLabels: Map<String, String>,
)
