package com.simad.global_search

import com.simad.global_search.data.files.FolderTraversal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTraversalTest {
    @Test
    fun selectedDescendantsAreQueriedOnceThroughTheirOwnGrantInEitherOrder() {
        for (roots in listOf(listOf("parent", "child"), listOf("child", "parent"))) {
            val scan = FolderTraversal()
            roots.forEach { scan.registerRoot(it) }
            val queries = mutableListOf<Pair<String, String>>()
            for (root in roots) {
                val directories = scan.Directories(root)
                while (true) {
                    val id = directories.next() ?: break
                    queries.add(root to id)
                    when (id) {
                        "parent" -> directories.add("intermediate")
                        "intermediate" -> directories.add("child")
                        "child" -> directories.add("grandchild")
                        "grandchild" -> directories.add("child")
                    }
                }
                assertFalse(directories.limited)
            }
            assertEquals(4, queries.size)
            assertEquals(listOf("child" to "child", "child" to "grandchild"), queries.filter { it.second in listOf("child", "grandchild") })
        }
    }

    @Test
    fun eitherGrantAloneCanStillReachTheChild() {
        for (root in listOf("parent", "child")) {
            val scan = FolderTraversal()
            scan.registerRoot(root)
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
        scan.registerRoot("0")
        scan.registerRoot("13")
        val directories = scan.Directories("0")
        for (depth in 0..12) {
            assertEquals(depth.toString(), directories.next())
            directories.add((depth + 1).toString())
        }
        assertEquals(null, directories.next())
        assertFalse(directories.limited)
        val nested = scan.Directories("13")
        assertEquals("13", nested.next())
        nested.add("14")
        assertEquals("14", nested.next())
    }

    @Test
    fun aDocumentIsIndexedOncePerProvider() {
        val provider = FolderTraversal()
        assertTrue(provider.includeFile("42"))
        assertFalse(provider.includeFile("42"))
        assertTrue(FolderTraversal().includeFile("42"))
    }
}
