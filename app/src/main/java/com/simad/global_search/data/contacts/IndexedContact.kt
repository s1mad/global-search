package com.simad.global_search.data.contacts

import com.simad.global_search.core.search.SearchDocument

data class IndexedContact(
    val id: String,
    val contactId: Long,
    val name: String,
    val number: String?,
    val document: SearchDocument,
    val normalizedNumber: String? = null,
    val lookupKey: String? = null,
)
