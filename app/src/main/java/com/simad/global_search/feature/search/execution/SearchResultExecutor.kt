package com.simad.global_search.feature.search.execution

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Telephony
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.data.sms.canReadSms
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.platform.browserSearchIntent
import com.simad.global_search.platform.startExternalActivity
import java.io.IOException

internal sealed interface ExecutionResult {
    data object Ignored : ExecutionResult

    data class Opened(val message: SearchMessage? = null) : ExecutionResult

    data class ChooseContact(val choices: ContactMenuChoices) : ExecutionResult

    data class OpenSettings(val setting: String) : ExecutionResult

    data class NeedsAccess(val source: SearchSource) : ExecutionResult

    data class Failed(val message: SearchMessage) : ExecutionResult
}

internal class SearchResultExecutor(
    private val context: Context,
    private val resolveContactChannels: (ResultAction.ContactMenu) -> Map<ContactChannel, List<ContactChoice>> = { context.contactChannels(it) },
    private val resolveContactLaunch: (ContactChannel, ContactNumber) -> ContactLaunch? = { channel, number -> context.contactLaunch(channel, number) },
    private val canReadFolder: (String) -> Boolean = { root ->
        context.contentResolver.persistedUriPermissions.any { it.isReadPermission && it.uri.toString() == root }
    },
) {
    private fun missingAccess(action: ResultAction): SearchSource? = when (action) {
        is ResultAction.OpenContact -> SearchSource.CONTACTS.takeUnless { context.canAccessContact(requiresAccess = true) }

        is ResultAction.ContactMenu -> SearchSource.CONTACTS.takeUnless { context.canAccessContact(action.requiresAccess) }

        is ResultAction.OpenContactChannel -> SearchSource.CONTACTS.takeUnless { context.canAccessContact(action.requiresAccess) }

        is ResultAction.CopyContactNumber -> SearchSource.CONTACTS.takeUnless { context.canAccessContact(action.requiresAccess) }

        is ResultAction.Dial -> SearchSource.CONTACTS.takeUnless { context.canAccessContact(action.requiresAccess) }

        is ResultAction.OpenCalendarEvent -> SearchSource.CALENDAR.takeUnless {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        }

        is ResultAction.OpenSmsConversation -> SearchSource.SMS.takeUnless { context.canReadSms() }

        is ResultAction.OpenSharedFile -> SearchSource.FILES.takeUnless { SharedStorageAccess.granted() }

        is ResultAction.OpenDocument -> SearchSource.FILES.takeIf {
            action.root != null && !canReadFolder(action.root)
        }

        else -> null
    }

    fun execute(
        result: SearchResult,
        action: ResultAction = result.action,
    ): ExecutionResult = missingAccess(result.action)?.let { ExecutionResult.NeedsAccess(it) } ?: executeAvailable(result, action)

    private fun executeAvailable(
        result: SearchResult,
        action: ResultAction,
    ): ExecutionResult = try {
        when (action) {
            ResultAction.None -> {
                ExecutionResult.Ignored
            }

            is ResultAction.LaunchApp -> {
                context
                    .getSystemService(LauncherApps::class.java)
                    .startMainActivity(
                        action.component,
                        Process.myUserHandle(),
                        null,
                        null,
                    )
                ExecutionResult.Opened()
            }

            is OpenAppSetting -> {
                ExecutionResult.OpenSettings(action.setting)
            }

            is ResultAction.SearchRuStore -> {
                val preferred = action.packageName?.let {
                    Intent(Intent.ACTION_VIEW, "rustore://apps.rustore.ru/app/$it".toUri()).setPackage("ru.vk.store")
                }
                if (preferred == null || !tryOpen(preferred)) {
                    context.startExternalActivity(browserSearchIntent(context = context, uri = action.url.toUri()))
                }
                ExecutionResult.Opened()
            }

            is ResultAction.OpenAssistant -> {
                val assistant = action.assistant
                val share = Intent(Intent.ACTION_SEND)
                    .setPackage(assistant.packageName)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, action.text)
                if (assistant.shareText && context.packageManager.resolveActivity(share, 0) != null && tryOpen(share)) {
                    ExecutionResult.Opened()
                } else {
                    val launch = context.packageManager.getLaunchIntentForPackage(assistant.packageName)
                    if (launch == null || !tryOpen(launch)) {
                        context.startExternalActivity(browserSearchIntent(context = context, uri = assistant.website.toUri()))
                    }
                    copyServiceQuery(result.title, action.text)
                    ExecutionResult.Opened()
                }
            }

            is ResultAction.CopyAndOpenApp -> {
                val intent = Intent.makeMainActivity(action.component)
                val app = context.packageManager.resolveActivity(intent, 0)
                if (app == null) {
                    ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
                } else {
                    copyServiceQuery(app.loadLabel(context.packageManager).toString(), action.text)
                    context.startExternalActivity(intent)
                    ExecutionResult.Opened()
                }
            }

            is ResultAction.ContactMenu -> {
                val channels = resolveContactChannels(action)
                if (channels.isEmpty()) {
                    ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
                } else {
                    ExecutionResult.ChooseContact(ContactMenuChoices.Channels(channels))
                }
            }

            is ResultAction.OpenContactChannel -> {
                val launch = resolveContactLaunch(action.channel, action.number)
                if (launch == null) {
                    ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
                } else {
                    launch.copiedNumber?.let { copy(label = context.getString(R.string.contact_phone_number), text = it) }
                    context.startExternalActivity(launch.intent)
                    ExecutionResult.Opened()
                }
            }

            is ResultAction.OpenSmsConversation -> {
                openSmsConversation(action)
            }

            is ResultAction.OpenUrlInBrowser -> {
                context.startExternalActivity(Intent(Intent.ACTION_VIEW, action.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(action.packageName))
                ExecutionResult.Opened()
            }

            is ResultAction.OpenSharedFile -> {
                val uri = SharedStorageAccess.uriFor(context, action.path)
                val intent = ResultAction.OpenDocument(uri.toString(), action.mime).externalIntent()
                context.startExternalActivity(requireNotNull(intent))
                ExecutionResult.Opened()
            }

            is ResultAction.CopyContactNumber -> {
                copy(label = context.getString(R.string.contact_phone_number), text = action.text)
                ExecutionResult.Opened()
            }

            is ResultAction.Copy -> {
                copy(
                    result.title,
                    action.text,
                )
                ExecutionResult.Opened()
            }

            is ResultAction.Dial -> {
                when {
                    action.numbers.isEmpty() -> {
                        ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
                    }

                    action.numbers.size == 1 -> {
                        context.startExternalActivity(requireNotNull(action.externalIntent()))
                        ExecutionResult.Opened()
                    }

                    else -> {
                        ExecutionResult.ChooseContact(ContactMenuChoices.Numbers(action.numbers))
                    }
                }
            }

            is ResultAction.OpenUrl -> {
                val intent = requireNotNull(action.externalIntent())
                val preferred = action.preferredPackage?.let { Intent(intent).setPackage(it) }
                if (preferred == null || !tryOpen(preferred)) {
                    context.startExternalActivity(intent)
                }
                ExecutionResult.Opened()
            }

            is ResultAction.OpenDocument,
            is ResultAction.OpenCalendarEvent,
            is ResultAction.OpenContact,
            is ResultAction.OpenSystemScreen,
            is ResultAction.SetTimer,
            is ResultAction.ShowPlace,
            -> {
                context.startExternalActivity(requireNotNull(action.externalIntent()))
                ExecutionResult.Opened()
            }
        }
    } catch (_: ActivityNotFoundException) {
        val message = when (action) {
            is ResultAction.OpenUrl,
            is ResultAction.OpenUrlInBrowser,
            is ResultAction.SearchRuStore,
            is ResultAction.OpenAssistant,
            -> SearchMessage.NO_BROWSER

            else -> SearchMessage.LAUNCH_FAILED
        }
        ExecutionResult.Failed(message)
    } catch (_: SecurityException) {
        missingAccess(result.action)?.let { ExecutionResult.NeedsAccess(it) } ?: ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
    } catch (_: IOException) {
        ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
    } catch (_: IllegalArgumentException) {
        ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
    }

    private fun openSmsConversation(action: ResultAction.OpenSmsConversation): ExecutionResult {
        val defaultApp = Telephony.Sms.getDefaultSmsPackage(context)
        if (defaultApp != null && action.messageId != null) {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, action.messageId)
            val message = Intent(Intent.ACTION_VIEW, uri).setPackage(defaultApp)
            if (message.resolveActivity(context.packageManager) != null && tryOpen(message)) return ExecutionResult.Opened()
        }
        val recipient = action.address.takeIf(String::isNotBlank)?.let {
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", it, null))
        }
        val preferred = recipient?.let { intent -> defaultApp?.let { Intent(intent).setPackage(it) } }
        if (preferred != null && tryOpen(preferred)) return ExecutionResult.Opened()
        if (recipient != null && tryOpen(recipient)) return ExecutionResult.Opened()
        val fallback = defaultApp?.let(context.packageManager::getLaunchIntentForPackage)
            ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        return if (tryOpen(fallback)) ExecutionResult.Opened() else ExecutionResult.Failed(SearchMessage.LAUNCH_FAILED)
    }

    private fun tryOpen(intent: Intent): Boolean = try {
        context.startExternalActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun copyServiceQuery(
        title: String,
        query: String,
    ) {
        copy(context.getString(R.string.search_shortcut), query)
        Toast.makeText(context, context.getString(R.string.assistant_query_copied, title), Toast.LENGTH_SHORT).show()
    }

    private fun copy(
        label: String,
        text: String,
    ) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
            ClipData.newPlainText(
                label,
                text,
            ),
        )
    }
}
