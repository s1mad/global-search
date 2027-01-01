package com.simad.global_search

import android.Manifest
import android.app.SearchManager
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.execution.ContactChoice
import com.simad.global_search.feature.search.execution.ContactMenuChoices
import com.simad.global_search.feature.search.execution.ExecutionResult
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ContactActionsUiTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun theContactMenuUsesOneDiscoveryAndRechecksTheChosenChannelOnLaunch() {
        var granted = true
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun checkPermission(
                permission: String,
                pid: Int,
                uid: Int,
            ): Int = when (permission) {
                Manifest.permission.READ_CONTACTS -> if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
                else -> super.checkPermission(permission, pid, uid)
            }
        }
        val number = checkNotNull(ContactNumber.from("+14155550112"))
        val choices = mapOf(ContactChannel.SMS to listOf(ContactChoice(number, copiesNumber = false)))
        var discoveries = 0
        var launches = 0
        val executor = SearchResultExecutor(
            context = context,
            resolveContactChannels = {
                discoveries++
                choices
            },
            resolveContactLaunch = { channel, actual ->
                assertEquals(ContactChannel.SMS, channel)
                assertEquals(number, actual)
                launches++
                null
            },
        )
        val result = SearchResult("contact", "Contact", "", SearchSource.CONTACTS, 1, ResultAction.ContactMenu(listOf(number), false, true))
        assertEquals(ExecutionResult.ChooseContact(ContactMenuChoices.Channels(choices)), executor.execute(result))
        assertEquals(1, discoveries)
        assertEquals(0, launches)
        val chosen = result.copy(action = ResultAction.OpenContactChannel(number, ContactChannel.SMS, requiresAccess = true))
        granted = false
        val withoutPhone = result.copy(action = ResultAction.OpenContact(42, "lookup"))
        assertEquals(ExecutionResult.NeedsAccess(SearchSource.CONTACTS), executor.execute(withoutPhone))
        assertEquals(ExecutionResult.NeedsAccess(SearchSource.CONTACTS), executor.execute(chosen))
        assertEquals(
            ExecutionResult.NeedsAccess(SearchSource.CONTACTS),
            executor.execute(result.copy(action = ResultAction.Dial(listOf(number.copyText), requiresAccess = true))),
        )
        assertEquals(0, launches)
        granted = true
        org.junit.Assert.assertTrue(executor.execute(chosen) is ExecutionResult.Failed)
        assertEquals(1, discoveries)
        assertEquals(1, launches)
    }

    @Test
    fun searchShowsAnAddressBookActionForAContactWithoutAPhoneNumber() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val context = instrument.targetContext
        val automation = instrument.uiAutomation
        automation.grantRuntimePermission(context.packageName, Manifest.permission.READ_CONTACTS)
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
        val resolver = context.contentResolver
        val rawContact = requireNotNull(resolver.insert(ContactsContract.RawContacts.CONTENT_URI, ContentValues()))
        var activity: SearchWindowActivity? = null
        try {
            val name = "No phone search fixture"
            resolver.insert(
                ContactsContract.Data.CONTENT_URI,
                ContentValues().apply {
                    put(ContactsContract.Data.RAW_CONTACT_ID, ContentUris.parseId(rawContact))
                    put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                },
            )
            activity = instrument.startActivitySync(
                Intent(context, SearchWindowActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                    .putExtra(SearchManager.QUERY, "contacts: $name"),
            ) as SearchWindowActivity

            val card = hasText(name) and hasText("Open contact") and hasClickAction()
            compose.waitUntil(5000) { compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(card).assertIsDisplayed()
        } finally {
            activity?.let { screen -> compose.runOnUiThread { screen.finish() } }
            resolver.delete(rawContact, null, null)
            automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun bothContactGesturesOfferTheSameActionsAndMessageQueryOmitsCall() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val context = instrument.targetContext
        val automation = instrument.uiAutomation
        automation.grantRuntimePermission(context.packageName, Manifest.permission.READ_CONTACTS)
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
        val resolver = context.contentResolver
        val rawContact = requireNotNull(resolver.insert(ContactsContract.RawContacts.CONTENT_URI, ContentValues()))
        var activity: SearchWindowActivity? = null
        try {
            val rawId = ContentUris.parseId(rawContact)
            val name = "Маша Search Fixture"
            resolver.insert(
                ContactsContract.Data.CONTENT_URI,
                ContentValues().apply {
                    put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                    put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                },
            )
            val numbers = listOf("+14155550112", "+14155550113")
            for (number in numbers) {
                resolver.insert(
                    ContactsContract.Data.CONTENT_URI,
                    ContentValues().apply {
                        put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        put(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                    },
                )
            }
            activity = instrument.startActivitySync(
                Intent(context, SearchWindowActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                    .putExtra(SearchManager.QUERY, "contacts: $name"),
            ) as SearchWindowActivity

            val menuPane = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))

            fun menuItem(text: String) = compose.onNode(menuPane and hasText(text))

            fun awaitMenuItem(text: String) = compose.waitUntil(5000) {
                compose.onAllNodes(menuPane and hasText(text)).fetchSemanticsNodes().isNotEmpty()
            }

            fun assertCopied(number: String) {
                val focusedActivity = checkNotNull(activity)
                compose.waitUntil(5000) { compose.runOnUiThread { focusedActivity.hasWindowFocus() } }
                val clipboard = focusedActivity.getSystemService(ClipboardManager::class.java)
                compose.runOnUiThread {
                    assertEquals(
                        number,
                        clipboard.primaryClip
                            ?.getItemAt(0)
                            ?.text
                            ?.toString(),
                    )
                }
            }

            val contact = hasText(name) and hasClickAction() and isEnabled()
            compose.waitUntil(5000) { compose.onAllNodes(contact).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(contact).performTouchInput { click() }
            awaitMenuItem("Call")
            menuItem("Copy number").assertIsDisplayed()
            menuItem("SMS").assertIsDisplayed().performClick()
            for (number in numbers) menuItem(number).assertIsDisplayed()
            menuItem("Back").performClick()
            menuItem("Call").assertIsDisplayed()
            menuItem("Close").performClick()

            compose.onNode(contact).performTouchInput { longClick() }
            awaitMenuItem("Call")
            menuItem("SMS").assertIsDisplayed()
            menuItem("Copy number").performClick()
            for (number in numbers) menuItem(number).assertIsDisplayed()
            menuItem("Back").performClick()
            menuItem("Copy number").performClick()
            menuItem(numbers.last()).performClick()
            assertCopied(numbers.last())

            val field = compose.onNode(hasSetTextAction())
            field.performTextReplacement("contacts: написать Маше")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Message").fetchSemanticsNodes().isNotEmpty()
            }
            field.performKeyInput { pressKey(Key.Enter) }
            awaitMenuItem("SMS")
            menuItem("Call").assertDoesNotExist()
            menuItem("Copy number").assertIsDisplayed()
            menuItem("Close").performClick()

            val unsaved = "(415) 555-0119"
            field.performTextReplacement(unsaved)
            val literal = hasText("415 555-0119") and hasClickAction() and isEnabled() and !hasSetTextAction()
            compose.waitUntil(5000) { compose.onAllNodes(literal).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(literal).performTouchInput { click() }
            awaitMenuItem("Call")
            awaitMenuItem("SMS")
            menuItem("Copy number").assertIsDisplayed()
            menuItem("Close").performClick()
            field.performTextReplacement("+7 (999) 123-45-67")
            val copyCard = hasText("+7 999 123-45-67") and hasClickAction() and !hasSetTextAction()
            compose.waitUntil(5000) { compose.onAllNodes(copyCard).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(copyCard).performTouchInput { longClick() }
            awaitMenuItem("Call")
            menuItem("SMS").assertIsDisplayed()
            menuItem("Copy number").performClick()
            assertCopied("+79991234567")
        } finally {
            activity?.let { screen -> compose.runOnUiThread { screen.finish() } }
            resolver.delete(rawContact, null, null)
            automation.dropShellPermissionIdentity()
        }
    }
}
