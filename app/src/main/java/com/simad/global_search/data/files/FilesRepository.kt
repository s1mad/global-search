package com.simad.global_search.data.files

import android.content.Context
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.fileIndex
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FilesRepository
    @Inject
    internal constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PreferencesRepository,
        private val permissions: FolderPermissions,
        private val timeSource: Clock,
        private val firstDraw: InitialDraw,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        private val _index = MutableStateFlow(
            FileIndexSnapshot(
                loading = preferences.state.value.fileIndex
                    .let { it.enabled && (it.folders.isNotEmpty() || it.mode == FileAccessMode.SHARED_STORAGE) },
            ),
        )
        internal val index = _index.asStateFlow()
        private val scanLock = Any()
        private var scan: Job? = null
        private var lastRefresh: Long? = null

        init {
            scope.launch(ioDispatcher) {
                preferences.state
                    .map { it.fileIndex }
                    .distinctUntilChanged()
                    .collect { refresh() }
            }
        }

        suspend fun refresh(force: Boolean = false): Unit = withContext(ioDispatcher) {
            synchronized(scanLock) {
                val options = preferences.state.value.fileIndex
                val granted = allowedRoots()
                val access = FileIndexScope.resolve(
                    enabled = options.enabled,
                    preferredMode = options.mode,
                    sharedGranted = SharedStorageAccess.granted(),
                    roots = options.folders.filterTo(linkedSetOf()) { it in granted },
                    readContents = options.fileContents,
                )
                val previous = _index.value
                val changed = previous.access != access
                if (!changed && !force && (scan?.isActive == true || lastRefresh?.let { timeSource.millis() - it < 30_000 } == true)) {
                    return@synchronized
                }
                scan?.cancel()
                val next = previous.start(access)
                _index.value = next
                lastRefresh = null
                scan = if (access.mode == null) {
                    null
                } else {
                    scope.launch(ioDispatcher) {
                        if (access.mode == FileAccessMode.SHARED_STORAGE) firstDraw.await()
                        scanIndex(next.scan, access, retainUntilReady = next.batches.isNotEmpty())
                    }
                }
            }
        }

        private suspend fun scanIndex(
            id: Long,
            access: FileIndexScope,
            retainUntilReady: Boolean,
        ) {
            val batches = mutableListOf<List<IndexedFile>>()
            val issue = try {
                when (access.mode) {
                    FileAccessMode.SHARED_STORAGE -> {
                        val limited = SharedStorageIndex.scan(
                            readContents = access.readContents,
                            active = { SharedStorageAccess.granted() && id == index.value.scan },
                        ) { batch ->
                            batches += batch
                            if (!retainUntilReady) publish(id) { it.copy(batches = batches.toList()) }
                        }
                        IndexIssue.Limited.takeIf { limited }
                    }

                    FileAccessMode.FOLDERS -> {
                        val result = indexFolders(access.roots.toList(), access.readContents) { entries ->
                            if (!retainUntilReady && allowedRoots().containsAll(access.roots)) publish(id) { it.copy(batches = listOf(entries)) }
                        }
                        batches += result.entries
                        result.issue
                    }

                    null -> {
                        return
                    }
                }
            } catch (_: IOException) {
                IndexIssue.Unavailable
            } catch (_: SecurityException) {
                batches.clear()
                IndexIssue.Unavailable
            }
            if ((access.mode == FileAccessMode.SHARED_STORAGE && !SharedStorageAccess.granted()) ||
                (access.mode == FileAccessMode.FOLDERS && !allowedRoots().containsAll(access.roots))
            ) {
                refresh()
                return
            }
            publish(id) {
                lastRefresh = timeSource.millis()
                it.copy(batches = batches.toList(), loading = false, issue = issue)
            }
        }

        private fun publish(
            id: Long,
            update: (FileIndexSnapshot) -> FileIndexSnapshot,
        ) {
            synchronized(scanLock) {
                _index.value = _index.value.fromScan(id, update)
            }
        }

        private suspend fun indexFolders(
            folders: List<String>,
            readContents: Boolean,
            publish: (List<IndexedFile>) -> Unit,
        ): FolderIndexResult {
            val results = mutableListOf<IndexedFile>()
            var unavailable = false
            var limited = folders.size > MAX_INDEXED_FOLDERS
            val contentBudget = FileContentBudget()
            for (folder in folders.take(MAX_INDEXED_FOLDERS)) {
                currentCoroutineContext().ensureActive()
                try {
                    val tree = folder.toUri()
                    val queue = ArrayDeque<Pair<String, Int>>()
                    queue.add(DocumentsContract.getTreeDocumentId(tree) to 0)
                    val visited = mutableSetOf<String>()
                    while (queue.isNotEmpty() && results.size < 5000 &&
                        visited.size < 1000
                    ) {
                        currentCoroutineContext().ensureActive()
                        val (parent, depth) = queue.removeFirst()
                        if (!visited.add(parent)) continue
                        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                            tree,
                            parent,
                        )
                        context.contentResolver
                            .query(
                                children,
                                arrayOf(
                                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                                ),
                                null,
                                null,
                                null,
                            )?.use { cursor ->
                                while (cursor.moveToNext() && results.size < 5000) {
                                    currentCoroutineContext().ensureActive()
                                    val id = cursor.getString(0) ?: continue
                                    val name = cursor.getString(1) ?: continue
                                    val mime = cursor.getString(2) ?: "application/octet-stream"
                                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                        if (depth < 12) {
                                            queue.add(id to depth + 1)
                                        } else {
                                            limited = true
                                        }
                                    } else {
                                        val uri = DocumentsContract.buildDocumentUriUsingTree(
                                            tree,
                                            id,
                                        )
                                        val content = if (readContents) {
                                            contentBudget.read(mime) { context.contentResolver.openInputStream(uri) }
                                        } else {
                                            ""
                                        }
                                        results += IndexedFile(
                                            uri = uri,
                                            name = name,
                                            mime = mime,
                                            root = folder,
                                            modified = cursor.getLong(3).takeIf { it > 0 },
                                            content = content,
                                            contentTerms = if (content.isEmpty()) "" else SearchNormalizer.normalize(content).normalized,
                                        )
                                        if (results.size % 100 == 0) {
                                            publish(results.toList())
                                        }
                                    }
                                }
                            }
                    }
                    if (queue.isNotEmpty() || results.size >= 5000) limited = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    unavailable = true
                }
            }
            val issue = when {
                unavailable -> IndexIssue.Unavailable
                limited || contentBudget.limited -> IndexIssue.Limited
                else -> null
            }
            return FolderIndexResult(results.distinctBy { it.uri }, issue)
        }

        fun allowedRoots(): Set<String> = permissions.readableFolders()

        private data class FolderIndexResult(
            val entries: List<IndexedFile>,
            val issue: IndexIssue?,
        )
    }
