package com.simad.global_search

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.execution.ContactLaunch
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.platform.externalActivityChooser
import com.simad.global_search.platform.openAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchExternalActivitiesTest {
    @Test
    fun settingsAndBrowserResultsStartOutsideTheSearchTask() {
        val context = LaunchRecorder()
        val executor = SearchResultExecutor(context)
        val url = "https://example.com/search?q=global"
        val browser = "com.example.browser"
        assertEquals(ExecutionResult.Opened(), executor.execute(result(ResultAction.OpenSystemScreen(Settings.ACTION_WIFI_SETTINGS))))
        assertEquals(ExecutionResult.Opened(), executor.execute(result(ResultAction.OpenUrlInBrowser(url, browser))))
        assertTrue(context.openAppInfo(browser))

        val (settings, page, details) = context.started
        assertEquals(Settings.ACTION_WIFI_SETTINGS, settings.action)
        assertEquals(url, page.dataString)
        assertEquals(browser, page.`package`)
        assertTrue(page.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, details.action)
        assertEquals("package:$browser", details.dataString)
        context.started.forEach(::assertNewTask)
    }

    @Test
    fun messagingChooserAndItsTargetsStartOutsideTheSearchTask() {
        val context = LaunchRecorder()
        val number = checkNotNull(ContactNumber.from("+14155550112"))
        val uri = Uri.fromParts("smsto", number.dial, null)
        val clients = listOf("com.example.first", "com.example.second")
        val options = clients.map { Intent(Intent.ACTION_SENDTO, uri).setPackage(it) }
        val executor = SearchResultExecutor(
            context,
            resolveContactLaunch = { _, _ -> ContactLaunch(externalActivityChooser(options)) },
        )
        val action = ResultAction.OpenContactChannel(number, ContactChannel.SMS, requiresAccess = false)
        assertEquals(ExecutionResult.Opened(), executor.execute(result(action)))

        val chooser = context.started.single()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertNewTask(chooser)
        val preferred = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        val alternatives = checkNotNull(IntentCompat.getParcelableArrayExtra(chooser, Intent.EXTRA_INITIAL_INTENTS, Intent::class.java))
        val launched = listOf(preferred) + alternatives.filterIsInstance<Intent>()
        assertEquals(clients, launched.map { it.`package` })
        for (intent in launched) {
            assertEquals(Intent.ACTION_SENDTO, intent.action)
            assertEquals(uri, intent.data)
            assertNewTask(intent)
        }
        assertTrue(options.all { it.flags == 0 })
    }

    private fun assertNewTask(intent: Intent) {
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun result(action: ResultAction) = SearchResult("result", "Result", "", SearchSource.ACTIONS, 1, action)

    private class LaunchRecorder : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        val started = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            started += intent
        }
    }
}
