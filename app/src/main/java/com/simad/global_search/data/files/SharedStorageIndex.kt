package com.simad.global_search.data.files

import android.net.Uri
import android.webkit.MimeTypeMap
import com.simad.global_search.core.search.SearchNormalizer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes

internal object SharedStorageIndex {
    suspend fun scan(
        readContents: Boolean,
        active: () -> Boolean,
        previous: List<List<IndexedFile>>,
        onDiscovery: (List<List<IndexedFile>>) -> Unit,
        root: File = SharedStorageAccess.root(),
        publish: (List<IndexedFile>) -> Unit,
    ): Boolean {
        val known = HashMap<String, IndexedFile>()
        for (batch in previous) {
            currentCoroutineContext().ensureActive()
            for (file in batch) file.uri.path?.let { known[it] = file }
        }
        if (known.isNotEmpty()) {
            val additions = mutableListOf<IndexedFile>()
            val retained = ArrayList<IndexedFile>(known.size)
            val retainKnown = { path: String -> known[path]?.let(retained::add) ?: false }
            visitFiles(root, active, retainKnown) { file, modified ->
                additions += entry(file, modified, null, null)
                additions.size < BATCH_SIZE
            }
            if (!active()) return false
            val removed = additions.size < BATCH_SIZE && retained.size < known.size
            if (removed || additions.isNotEmpty()) {
                val kept = if (removed) retained.chunked(BATCH_SIZE) else previous
                onDiscovery(if (additions.isEmpty()) kept else kept + listOf(additions))
            }
        }
        val contentBudget = if (readContents) FileContentBudget() else null
        val batch = mutableListOf<IndexedFile>()
        visitFiles(root, active) { file, modified ->
            batch += entry(file, modified, known[file.path], contentBudget)
            if (batch.size == BATCH_SIZE) {
                if (!active()) return@visitFiles false
                publish(batch.toList())
                batch.clear()
            }
            true
        }
        if (batch.isNotEmpty() && active()) publish(batch.toList())
        return contentBudget?.limited == true
    }

    private fun entry(
        file: File,
        modified: Long?,
        previous: IndexedFile?,
        budget: FileContentBudget?,
    ): IndexedFile {
        val mime = previous?.mime ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
        val content = budget?.read(mime) { Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS) }.orEmpty()
        if (previous != null && previous.modified == modified && previous.content == content) return previous
        return IndexedFile(
            uri = previous?.uri ?: Uri.fromFile(file),
            name = file.name,
            mime = mime,
            root = null,
            modified = modified,
            content = content,
            contentTerms = if (content.isEmpty()) "" else SearchNormalizer.normalize(content).normalized,
        )
    }

    internal suspend fun visitFiles(
        root: File,
        active: () -> Boolean,
        skip: (String) -> Boolean = { false },
        visit: (File, Long?) -> Boolean,
    ) {
        val directories = ArrayDeque<File>().apply { add(root) }
        while (directories.isNotEmpty() && active()) {
            currentCoroutineContext().ensureActive()
            val directory = directories.removeLast()
            val canonical = try {
                directory.canonicalFile
            } catch (_: IOException) {
                continue
            }
            if (canonical != directory) continue
            val children = directory.listFiles()
            if (children == null) {
                if (directory == root) throw IOException("Cannot list shared storage")
                continue
            }
            for (file in children) {
                currentCoroutineContext().ensureActive()
                if (skip(file.path) || !SharedStorageAccess.includes(root, file)) continue
                val attributes = try {
                    Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                } catch (_: IOException) {
                    continue
                }
                if (attributes.isDirectory) {
                    directories.add(file)
                } else if (attributes.isRegularFile && file.canRead()) {
                    if (!visit(file, attributes.lastModifiedTime().toMillis().takeIf { it > 0 })) return
                }
            }
        }
    }

    private const val BATCH_SIZE = 256
}
