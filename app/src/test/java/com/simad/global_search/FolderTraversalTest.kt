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
                    val id = directories.next() ?: break
                    queries.add(id)
                    when (id) {
                        "parent" -> directories.add("intermediate")
                        "intermediate" -> directories.add("child")
                        "child" -> directories.add("grandchild")
                        "grandchild" -> directories.add("child")
                    }
                    directories.complete(id)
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
        assertEquals("child", selected.next())
        selected.add("subfolder-id", "North")
        selected.complete("child")
        val parent = scan.Directories("parent", "Root")
        assertEquals("parent", parent.next())
        parent.add("child", "Selected")
        parent.complete("parent")
        assertEquals("subfolder-id", parent.next())
        assertEquals("Root/Selected/North", parent.path)
    }

    @Test
    fun eitherGrantAloneCanStillReachTheChild() {
        for (root in listOf("parent", "child")) {
            val scan = FolderTraversal()
            val directories = scan.Directories(root)
            if (root == "parent") {
                assertEquals("parent", directories.next())
                directories.add("child")
            }
            assertEquals("child", directories.next())
        }
    }

    @Test
    fun aSeparateGrantAtTheDepthLimitStartsItsOwnTraversal() {
        val scan = FolderTraversal()
        val directories = scan.Directories("0")
        for (depth in 0..12) {
            assertEquals(depth.toString(), directories.next())
            directories.add((depth + 1).toString())
            directories.complete(depth.toString())
        }
        assertEquals(null, directories.next())
        assertTrue(directories.limited)
        val nested = scan.Directories("13")
        assertEquals("13", nested.next())
        nested.add("14")
        assertEquals("14", nested.next())
    }

    @Test
    fun aNestedGrantKeepsItsPlaceBeforeASiblingThatFillsTheIndex() {
        val scan = FolderTraversal()
        val parent = scan.Directories("root")
        assertEquals("root", parent.next())
        parent.add("selected")
        parent.add("large")
        parent.complete("root")
        val results = mutableListOf<String>()
        while (results.size < 5000) {
            val id = parent.next() ?: break
            repeat(if (id == "selected") 2000 else 28000) { index ->
                if (results.size < 5000 && scan.includeFile("$id/$index")) results.add(id)
            }
            parent.complete(id)
        }
        assertEquals(2000, results.count { it == "selected" })
        assertEquals(3000, results.count { it == "large" })
        assertEquals(null, scan.Directories("selected").next())
    }

    @Test
    fun aFailedSubfolderCanBeReadThroughAnotherGrantWithoutRepeatingCompletedQueries() {
        val scan = FolderTraversal()
        val child = scan.Directories("child")
        assertEquals("child", child.next())
        child.add("readable")
        child.add("failed")
        child.complete("child")
        assertEquals("readable", child.next())
        child.complete("readable")
        assertEquals("failed", child.next())
        val parent = scan.Directories("parent")
        assertEquals("parent", parent.next())
        parent.add("child")
        parent.complete("parent")
        assertEquals("failed", parent.next())
        parent.complete("failed")
        assertEquals(null, parent.next())
    }

    @Test
    fun aFailedDirectGrantCanBeRetriedThroughItsParent() {
        val scan = FolderTraversal()
        assertEquals("child", scan.Directories("child").next())
        val parent = scan.Directories("parent")
        assertEquals("parent", parent.next())
        parent.add("child")
        parent.complete("parent")
        assertEquals("child", parent.next())
        parent.complete("child")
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
