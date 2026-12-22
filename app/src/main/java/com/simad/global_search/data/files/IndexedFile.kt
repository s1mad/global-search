package com.simad.global_search.data.files

import android.net.Uri
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchDocument

data class IndexedFile(
    val uri: Uri,
    val name: String,
    val mime: String,
    val root: String?,
    val modified: Long? = null,
    val content: String = "",
    val contentTerms: String = "",
    val parentPath: String? = null,
) {
    val category = FileCategory.classify(name, mime)
    val id = uri.toString()
    val document by lazy { SearchDocument.create(id = id, labels = listOf(name)) }
}
