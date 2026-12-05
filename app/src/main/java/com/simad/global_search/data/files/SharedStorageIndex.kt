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
        publish: (List<IndexedFile>) -> Unit,
    ): Boolean {
        val root = SharedStorageAccess.root()
        val directories = ArrayDeque<File>().apply { add(root) }
        val contentBudget = FileContentBudget()
        val batch = mutableListOf<IndexedFile>()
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
                if (!SharedStorageAccess.includes(root, file)) continue
                val attributes = try {
                    Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                } catch (_: IOException) {
                    continue
                }
                if (attributes.isDirectory) {
                    directories.add(file)
                } else if (attributes.isRegularFile && file.canRead()) {
                    val uri = Uri.fromFile(file)
                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                        ?: "application/octet-stream"
                    val content = if (readContents) {
                        contentBudget.read(mime) { Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS) }
                    } else {
                        ""
                    }
                    batch += IndexedFile(
                        uri = uri,
                        name = file.name,
                        mime = mime,
                        root = null,
                        modified = attributes.lastModifiedTime().toMillis().takeIf { it > 0 },
                        content = content,
                        contentTerms = if (content.isEmpty()) "" else SearchNormalizer.normalize(content).normalized,
                    )
                    if (batch.size == 256) {
                        if (!active()) return false
                        publish(batch.toList())
                        batch.clear()
                    }
                }
            }
        }
        if (batch.isNotEmpty() && active()) publish(batch.toList())
        return contentBudget.limited
    }
}
