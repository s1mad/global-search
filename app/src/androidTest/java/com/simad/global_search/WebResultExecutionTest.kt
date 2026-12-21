package com.simad.global_search

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class WebResultExecutionTest {
    private val url = "https://www.google.com/search?q=fixture"
    private val google = SearchResult("google", "Google", "", SearchSource.WEB, 1, ResultAction.OpenUrl(url))

    @Test
    fun customHttpLinkKeepsItsSchemeAndEscapesWhenHandedOff() {
        val address = "http://example.com/my%20search?q=two%20words"
        val intents = mutableListOf<Intent>()
        val result = executor { intents += it }.execute(google.copy(action = ResultAction.OpenUrl(address)))
        assertEquals(ExecutionResult.Opened(), result)
        assertEquals(Intent.ACTION_VIEW, intents.single().action)
        assertEquals(address, intents.single().dataString)
    }

    @Test
    fun onlyAMissingWebHandlerReportsNoBrowser() {
        val missing = executor { throw ActivityNotFoundException() }
        assertEquals(ExecutionResult.Failed(SearchMessage.NO_BROWSER), missing.execute(google))
        val screen = google.copy(action = ResultAction.OpenSystemScreen("missing"))
        assertEquals(ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED), missing.execute(screen))
        val blocked = executor { throw SecurityException() }
        assertEquals(ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED), blocked.execute(google))
    }

    @Test
    fun missingPreferredAppStillAllowsAnotherHandlerToOpenTheLink() {
        val packages = mutableListOf<String?>()
        val executor = executor {
            assertEquals(url, it.dataString)
            packages += it.`package`
            if (it.`package` != null) throw ActivityNotFoundException()
        }
        val link = google.copy(action = ResultAction.OpenUrl(url, preferredPackage = "preferred"))
        assertEquals(ExecutionResult.Opened(), executor.execute(link))
        assertEquals(listOf("preferred", null), packages)
    }

    private fun executor(open: (Intent) -> Unit) = SearchResultExecutor(
        object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun startActivity(intent: Intent) = open(intent)
        },
    )
}
