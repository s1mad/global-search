package com.simad.global_search

import com.simad.global_search.data.files.DocumentText
import com.simad.global_search.data.files.FileContentBudget
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class FileContentBudgetTest {
    @Test
    fun expectedTextLimitsDoNotFlagTheFileIndex() {
        val count = FileContentBudget()
        repeat(200) { assertEquals("a", count.read("text/plain") { "a".byteInputStream() }) }
        assertEquals("", count.read("text/plain") { throw AssertionError("Past the file limit") })
        assertFalse(count.limited)

        val size = FileContentBudget()
        val text = "a".repeat(DocumentText.MAX_BYTES)
        repeat(32) { assertEquals(text, size.read("text/plain") { text.byteInputStream() }) }
        assertEquals("", size.read("text/plain") { throw AssertionError("Past the byte limit") })
        assertFalse(size.limited)
    }

    @Test
    fun unsupportedContentIsSkippedWithoutAnIndexIssue() {
        val budget = FileContentBudget()
        assertEquals("", budget.read("text/plain") { ByteArray(DocumentText.MAX_BYTES + 1).inputStream() })
        assertEquals("", budget.read("text/plain") { byteArrayOf(-1).inputStream() })
        assertEquals("", budget.read("application/pdf") { throw AssertionError("Unsupported") })
        assertFalse(budget.limited)
        assertEquals("ok", budget.read("text/plain") { "ok".byteInputStream() })
    }

    @Test
    fun genuineReadFailuresAreReportedAndCancellationPropagates() {
        val budget = FileContentBudget()
        assertThrows(CancellationException::class.java) { budget.read("text/plain") { throw CancellationException() } }
        assertFalse(budget.limited)
        assertEquals("", budget.read("text/plain") { throw IOException() })
        assertTrue(budget.limited)
        val missing = FileContentBudget()
        assertEquals("", missing.read("text/plain") { null })
        assertTrue(missing.limited)
    }
}
