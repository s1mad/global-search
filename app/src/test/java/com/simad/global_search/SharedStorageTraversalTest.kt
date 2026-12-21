package com.simad.global_search

import com.simad.global_search.data.files.SharedStorageIndex
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class SharedStorageTraversalTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun discoveryVerifiesOnlyNewPathsAndSkipsPrivateFoldersAndLinks() = runBlocking {
        val root = folder.root.canonicalFile
        val directory = root.resolve("Documents").apply { mkdir() }
        val known = List(300) { directory.resolve("old$it.txt").apply { createNewFile() }.path }.toSet()
        val added = directory.resolve("new.txt").apply { createNewFile() }
        for (path in listOf("Android/data", "android/Obb")) {
            root
                .resolve(path)
                .apply { mkdirs() }
                .resolve("private.txt")
                .createNewFile()
        }
        Files.createSymbolicLink(root.resolve("alias").toPath(), directory.toPath())
        Files.createSymbolicLink(root.resolve("shortcut").toPath(), added.toPath())
        val found = mutableListOf<File>()
        SharedStorageIndex.visitFiles(root, { true }, known::contains) { file, _ ->
            found += file
            true
        }
        assertEquals(listOf(added), found)
    }

    @Test
    fun cancelledScanStopsEvenInsideOneDirectory() = runBlocking {
        val root = folder.root.canonicalFile
        repeat(300) { root.resolve("$it").createNewFile() }
        var visits = 0
        val job = launch {
            SharedStorageIndex.visitFiles(root, { true }) { _, _ ->
                visits++
                cancel()
                true
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, visits)
    }
}
