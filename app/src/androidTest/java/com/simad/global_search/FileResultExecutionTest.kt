package com.simad.global_search

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class FileResultExecutionTest {
    @Test
    fun openingAndCopyingUseTheSameOriginalFolderAccess() {
        val opened = mutableListOf<Intent>()
        var clipboardRequests = 0
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun startActivity(intent: Intent) {
                opened += intent
            }

            override fun getSystemService(name: String): Any? {
                if (name == Context.CLIPBOARD_SERVICE) clipboardRequests++
                return super.getSystemService(name)
            }
        }
        val root = "content://test/tree/documents"
        val uri = "content://test/document/report"
        val file = SearchResult("report", "Report", "", SearchSource.FILES, 1, ResultAction.OpenDocument(uri, "text/plain", root))
        var allowed = false
        var checks = 0
        val executor = SearchResultExecutor(
            context,
            canReadFolder = {
                assertEquals(root, it)
                checks++
                allowed
            },
        )
        val actions = listOf(file.action, ResultAction.Copy(uri), ResultAction.Copy("matching excerpt"))
        for (action in actions) {
            assertEquals(ExecutionResult.NeedsAccess(SearchSource.FILES), executor.execute(file, action))
        }
        assertEquals(0, opened.size)
        assertEquals(0, clipboardRequests)
        assertEquals(actions.size, checks)

        allowed = true
        for (action in actions) {
            assertEquals(ExecutionResult.Opened(), executor.execute(file, action))
        }
        val intent = opened.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(uri, intent.dataString)
        assertEquals("text/plain", intent.type)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        assertEquals(2, clipboardRequests)
        assertEquals(2 * actions.size, checks)
    }
}
