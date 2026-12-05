package com.simad.global_search.data.device

import com.simad.global_search.data.index.IndexIssue

data class SourceStatus(
    val appsLoading: Boolean = true,
    val appsError: IndexIssue? = null,
    val contactsError: IndexIssue? = null,
    val calendarError: IndexIssue? = null,
    val filesError: IndexIssue? = null,
    val contactsIndexed: Boolean = true,
    val filesLoading: Boolean = false,
    val fileIndexGeneration: Long? = null,
    val calendarIndexGeneration: Long? = null,
    val calendarLoading: Boolean = false,
)
