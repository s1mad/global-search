package com.simad.global_search

import com.simad.global_search.data.files.FolderTraversal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTraversalTest {
    @Test
    fun selectedDescendantsAreQueriedOnceInEitherOrder() {
        for (roots in listOf(listOf("parent", "child"), listOf("child", "parent"))) {
            val scan = FolderTraversal()
            val queries = mutableListOf<String>()
            for (root in roots) {
                val directories = scan.Directories(root)
                while (true) {
                    val id = directories.next()?.id ?: break
                    queries.add(id)
                    when (id) {
                        "parent" -> directories.add("intermediate")
                        "intermediate" -> directories.add("child")
                        "child" -> directories.add("grandchild")
                        "grandchild" -> directories.add("child")
                    }
                    directories.complete()
                }
                assertFalse(directories.limited)
            }
            assertEquals(4, queries.size)
            assertEquals(setOf("parent", "intermediate", "child", "grandchild"), queries.toSet())
        }
    }

    @Test
    fun pathUsesDirectoryNamesWhenAnOverlappingGrantReusesTraversal() {
        val scan = FolderTraversal()
        val selected = scan.Directories("child", "Selected")
        assertEquals("child", selected.next()?.id)
        selected.add("subfolder-id", "North")
        selected.complete()
        val parent = scan.Directories("parent", "Root")
        assertEquals("parent", parent.next()?.id)
        parent.add("child", "Selected")
        parent.complete()
        val subfolder = requireNotNull(parent.next())
        assertEquals("subfolder-id", subfolder.id)
        assertEquals("Root/Selected/North", subfolder.path)
    }

    @Test
    fun eitherGrantAloneCanStillReachTheChild() {
        for (root in listOf("parent", "child")) {
            val scan = FolderTraversal()
            val directories = scan.Directories(root)
            if (root == "parent") {
                assertEquals("parent", directories.next()?.id)
                directories.add("child")
            }
            assertEquals("child", directories.next()?.id)
        }
    }

    @Test
    fun aSeparateGrantAtTheDepthLimitStartsItsOwnTraversal() {
        val scan = FolderTraversal()
        val directories = scan.Directories("0")
        for (depth in 0..12) {
            assertEquals(depth.toString(), directories.next()?.id)
            directories.add((depth + 1).toString())
            directories.complete()
        }
        assertEquals(null, directories.next())
        assertTrue(directories.limited)
        val nested = scan.Directories("13")
        assertEquals("13", nested.next()?.id)
        nested.add("14")
        assertEquals("14", nested.next()?.id)
    }

    @Test
    fun aNestedGrantKeepsItsPlaceBeforeASiblingThatFillsTheIndex() {
        val scan = FolderTraversal()
        val parent = scan.Directories("root")
        assertEquals("root", parent.next()?.id)
        parent.add("selected")
        parent.add("large")
        parent.complete()
        val results = mutableListOf<String>()
        while (results.size < 5000) {
            val id = parent.next()?.id ?: break
            repeat(if (id == "selected") 2000 else 28000) { index ->
                if (results.size < 5000 && scan.includeFile("$id/$index")) results.add(id)
            }
            parent.complete()
        }
        assertEquals(2000, results.count { it == "selected" })
        assertEquals(3000, results.count { it == "large" })
        assertEquals(null, scan.Directories("selected").next())
    }

    @Test
    fun aFailedSubfolderCanBeReadThroughAnotherGrantWithoutRepeatingCompletedQueries() {
        val scan = FolderTraversal()
        val child = scan.Directories("child")
        assertEquals("child", child.next()?.id)
        child.add("readable")
        child.add("failed")
        child.complete()
        assertEquals("readable", child.next()?.id)
        child.complete()
        assertEquals("failed", child.next()?.id)
        val parent = scan.Directories("parent")
        assertEquals("parent", parent.next()?.id)
        parent.add("child")
        parent.complete()
        assertEquals("failed", parent.next()?.id)
        parent.complete()
        assertEquals(null, parent.next())
    }

    @Test
    fun aFailedDirectGrantCanBeRetriedThroughItsParent() {
        val scan = FolderTraversal()
        assertEquals("child", scan.Directories("child").next()?.id)
        val parent = scan.Directories("parent")
        assertEquals("parent", parent.next()?.id)
        parent.add("child")
        parent.complete()
        assertEquals("child", parent.next()?.id)
        parent.complete()
        assertEquals(null, scan.Directories("child").next())
    }

    @Test
    fun aDocumentIsIndexedOncePerProvider() {
        val provider = FolderTraversal()
        assertTrue(provider.includeFile("42"))
        assertFalse(provider.includeFile("42"))
        assertTrue(FolderTraversal().includeFile("42"))
    }
}
