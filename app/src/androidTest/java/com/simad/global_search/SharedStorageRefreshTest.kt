package com.simad.global_search

import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.data.files.IndexedFile
import com.simad.global_search.data.files.SharedStorageIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SharedStorageRefreshTest {
    @Test
    fun newNamesArriveBeforeVerificationAndContentIsRecheckedEvenWithSameTimestamp() = withStorage { root ->
        val changed = root.resolve("changed.txt").apply { writeText("before") }
        val deleted = root.resolve("deleted.txt").apply { writeText("deleted") }
        root.resolve("stable.txt").writeText("stable")
        val previous = scan(root)
        val timestamp = changed.lastModified()
        changed.writeText("edited")
        assertTrue(changed.setLastModified(timestamp))
        assertTrue(deleted.delete())
        root.resolve("new.txt").writeText("fresh")
        val phases = mutableListOf<String>()
        val final = mutableListOf<IndexedFile>()
        SharedStorageIndex.scan(true, { true }, previous, { preview ->
            phases += "discovery"
            val files = preview.flatten()
            assertEquals(listOf("changed.txt", "new.txt", "stable.txt"), files.map { it.name }.sorted())
            assertEquals("", files.single { it.name == "new.txt" }.content)
        }, root) {
            phases += "verified"
            final += it
        }
        assertEquals(listOf("discovery", "verified"), phases)
        assertEquals(3, final.size)
        assertEquals(setOf("stable", "edited", "fresh"), final.map { it.content }.toSet())
        assertSame(previous.flatten().single { it.name == "stable.txt" }, final.single { it.name == "stable.txt" })
    }

    @Test
    fun largeAdditionIsBoundedButAllNamesSurviveTheTextBudget() = withStorage { root ->
        root.resolve("old.txt").writeText("old")
        val previous = scan(root)
        repeat(300) { root.resolve("$it.txt").writeText("text") }
        val final = mutableListOf<IndexedFile>()
        var early = 0
        val limited = SharedStorageIndex.scan(true, { true }, previous, { early += it.flatten().size }, root) { final += it }
        assertFalse(limited)
        assertEquals(257, early)
        assertEquals(301, final.size)
        assertEquals(301, final.map { it.id }.toSet().size)
        assertEquals(200, final.count { it.content.isNotEmpty() })
    }

    @Test
    fun revokedAccessBlocksBothPublications() = withStorage { root ->
        root.resolve("old.txt").createNewFile()
        val previous = scan(root)
        root.resolve("new.txt").createNewFile()
        var checks = 0
        SharedStorageIndex.scan(false, { ++checks == 1 }, previous, { error("early publication") }, root) {
            error("verified publication")
        }
        assertTrue(checks > 1)
    }

    private suspend fun scan(root: File): List<List<IndexedFile>> {
        val batches = mutableListOf<List<IndexedFile>>()
        SharedStorageIndex.scan(true, { true }, emptyList(), { error("cold scan") }, root) { batches += it }
        return batches
    }

    private fun withStorage(test: suspend (File) -> Unit) = runBlocking {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root = Files.createTempDirectory(cache.toPath(), "shared").toFile().canonicalFile
        try {
            test(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
