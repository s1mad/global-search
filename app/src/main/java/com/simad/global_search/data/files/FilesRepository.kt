package com.simad.global_search.data.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.index.readProvider
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.fileIndex
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FilesRepository
    @Inject
    internal constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PreferencesRepository,
        private val permissions: FolderPermissions,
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

        init {
            scope.launch(ioDispatcher) {
                preferences.state
                    .map { it.fileIndex }
                    .distinctUntilChanged()
                    .collect { refresh(queueIfBusy = false) }
            }
        }

        suspend fun refresh(queueIfBusy: Boolean = true): Unit = withContext(ioDispatcher) {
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
                val next = previous.start(access, queueIfBusy)
                if (next.scan == previous.scan) {
                    _index.value = next
                    return@synchronized
                }
                scan?.cancel()
                _index.value = next
                scan = if (access.mode == null) {
                    null
                } else {
                    scope.launch(ioDispatcher) {
                        if (access.mode == FileAccessMode.SHARED_STORAGE) firstDraw.await()
                        var current = next
                        while (current.loading) {
                            ensureActive()
                            publish(current.scan) { it.copy(refreshPending = false) }
                            current = scanIndex(current.scan, access, previous = current.batches) ?: break
                        }
                    }
                }
            }
        }

        private suspend fun scanIndex(
            id: Long,
            access: FileIndexScope,
            previous: List<List<IndexedFile>>,
        ): FileIndexSnapshot? {
            val batches = mutableListOf<List<IndexedFile>>()
            val issue = try {
                when (access.mode) {
                    FileAccessMode.SHARED_STORAGE -> {
                        val limited = SharedStorageIndex.scan(
                            readContents = access.readContents,
                            active = { SharedStorageAccess.granted() && id == index.value.scan },
                            previous = previous,
                            onDiscovery = { preview -> publish(id) { it.copy(batches = preview) } },
                        ) { batch ->
                            batches += batch
                            if (previous.isEmpty()) publish(id) { it.copy(batches = batches.toList()) }
                        }
                        IndexIssue.Limited.takeIf { limited }
                    }

                    FileAccessMode.FOLDERS -> {
                        val result = indexFolders(access.roots.toList(), access.readContents) { entries ->
                            if (previous.isEmpty() && allowedRoots().containsAll(access.roots)) publish(id) { it.copy(batches = listOf(entries)) }
                        }
                        batches += result.entries
                        result.issue
                    }

                    null -> {
                        return null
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
                publish(id) { it.start(FileIndexScope()) }
                refresh(queueIfBusy = false)
                return null
            }
            return synchronized(scanLock) {
                val current = _index.value
                if (current.scan != id) return@synchronized null
                current.finish(batches.toList(), issue).also { _index.value = it }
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
            val providers = mutableMapOf<String, FolderTraversal>()
            for ((position, folder) in folders.take(MAX_INDEXED_FOLDERS).withIndex()) {
                currentCoroutineContext().ensureActive()
                try {
                    val tree = folder.toUri()
                    val provider = providers.getOrPut(requireNotNull(tree.authority)) { FolderTraversal() }
                    val rootId = DocumentsContract.getTreeDocumentId(tree)
                    val directories = provider.Directories(rootId, folderPath(tree, rootId, position))
                    while (results.size < 5000) {
                        currentCoroutineContext().ensureActive()
                        val parent = directories.next() ?: break
                        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                            tree,
                            parent,
                        )
                        context.contentResolver
                            .readProvider(
                                children,
                                arrayOf(
                                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                                ),
                            ) { cursor, signal ->
                                while (cursor.moveToNext() && results.size < 5000) {
                                    signal.throwIfCanceled()
                                    val id = cursor.getString(0) ?: continue
                                    val name = cursor.getString(1) ?: continue
                                    val mime = cursor.getString(2) ?: "application/octet-stream"
                                    val modified = cursor.getLong(3).takeIf { it > 0 }
                                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                        directories.add(id, name)
                                    } else if (provider.includeFile(id)) {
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
                                            parentPath = directories.path,
                                            modified = modified,
                                            content = content,
                                            contentTerms = if (content.isEmpty()) "" else SearchNormalizer.normalize(content).normalized,
                                        )
                                        if (results.size % 100 == 0) {
                                            publish(results.toList())
                                        }
                                    }
                                }
                                directories.complete(parent)
                            } ?: run { unavailable = true }
                    }
                    if (directories.limited || results.size >= 5000) limited = true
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
            return FolderIndexResult(results, issue)
        }

        private suspend fun folderPath(
            tree: Uri,
            id: String,
            position: Int,
        ): String {
            if (tree.authority == "com.android.externalstorage.documents" && ':' in id) {
                val volume = id.substringBefore(':')
                val path = id.substringAfter(':').trimEnd('/')
                if (volume == "primary") return path.ifEmpty { context.getString(R.string.folder_internal_storage) }
                return if (path.isEmpty()) volume else "$volume/$path"
            }
            val name = try {
                context.contentResolver.readProvider(
                    DocumentsContract.buildDocumentUriUsingTree(tree, id),
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                ) { cursor, signal ->
                    signal.throwIfCanceled()
                    if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            return name?.takeIf(String::isNotBlank) ?: context.getString(R.string.folder_number, position + 1)
        }

        fun allowedRoots(): Set<String> = permissions.readableFolders()

        private data class FolderIndexResult(
            val entries: List<IndexedFile>,
            val issue: IndexIssue?,
        )
    }
