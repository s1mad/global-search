package com.simad.global_search.data.files

import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.index.IndexIssue

internal data class FileIndexScope(
    val mode: FileAccessMode? = null,
    val roots: Set<String> = emptySet(),
    val readContents: Boolean = false,
) {
    companion object {
        fun resolve(
            enabled: Boolean,
            preferredMode: FileAccessMode,
            sharedGranted: Boolean,
            roots: Set<String>,
            readContents: Boolean,
        ): FileIndexScope {
            if (!enabled) return FileIndexScope()
            val mode = when {
                preferredMode == FileAccessMode.SHARED_STORAGE && sharedGranted -> FileAccessMode.SHARED_STORAGE
                roots.isNotEmpty() -> FileAccessMode.FOLDERS
                else -> null
            }
            return FileIndexScope(mode, roots.takeIf { mode == FileAccessMode.FOLDERS }.orEmpty(), mode != null && readContents)
        }
    }
}

internal data class FileIndexSnapshot(
    val access: FileIndexScope = FileIndexScope(),
    val generation: Long = 0,
    val scan: Long = 0,
    val batches: List<List<IndexedFile>> = emptyList(),
    val loading: Boolean = false,
    val issue: IndexIssue? = null,
    val refreshPending: Boolean = false,
) {
    fun start(
        scope: FileIndexScope,
        queueIfBusy: Boolean = false,
    ): FileIndexSnapshot {
        val sameScope = access == scope
        if (sameScope && loading && scope.mode != null) {
            return if (queueIfBusy && !refreshPending) copy(refreshPending = true) else this
        }
        return FileIndexSnapshot(
            access = scope,
            generation = if (sameScope) generation else generation + 1,
            scan = scan + 1,
            batches = batches.takeIf { sameScope }.orEmpty(),
            loading = scope.mode != null,
        )
    }

    fun finish(
        entries: List<List<IndexedFile>>,
        error: IndexIssue?,
    ): FileIndexSnapshot {
        val completed = copy(batches = entries, loading = false, issue = error, refreshPending = false)
        return if (refreshPending) completed.start(access) else completed
    }

    fun fromScan(
        id: Long,
        update: (FileIndexSnapshot) -> FileIndexSnapshot,
    ): FileIndexSnapshot = if (scan == id) update(this) else this
}
