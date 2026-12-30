package com.simad.global_search.feature.search.model

import android.content.ComponentName
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.SearchServiceDestination

sealed interface ResultAction {
    data object None : ResultAction

    data class LaunchApp(val component: ComponentName) : ResultAction

    data class OpenUrl(
        val url: String,
        val preferredPackage: String? = null,
    ) : ResultAction

    data class OpenUrlInBrowser(
        val url: String,
        val packageName: String,
    ) : ResultAction

    data class OpenDocument(
        val uri: String,
        val mime: String,
        val root: String? = null,
    ) : ResultAction

    data class OpenSharedFile(
        val path: String,
        val mime: String,
    ) : ResultAction

    data class OpenCalendarEvent(
        val id: Long,
        val start: Long,
        val end: Long,
    ) : ResultAction

    data class OpenSmsConversation(
        val address: String,
        val messageId: Long? = null,
    ) : ResultAction

    data class OpenSystemScreen(val action: String) : ResultAction

    data class SetTimer(val seconds: Int) : ResultAction

    data class ShowPlace(val query: String) : ResultAction

    data class Copy(
        val text: String,
        val conversionSide: ConversionSide? = null,
    ) : ResultAction

    data class CopyContactNumber(
        val text: String,
        val requiresAccess: Boolean = true,
    ) : ResultAction

    data class Dial(
        val numbers: List<String>,
        val requiresAccess: Boolean = false,
        val showMenu: Boolean = false,
    ) : ResultAction

    data class ContactMenu(
        val numbers: List<ContactNumber>,
        val messagesOnly: Boolean,
        val requiresAccess: Boolean = true,
        val messengers: Set<ContactMessenger> = ContactMessenger.entries.toSet(),
    ) : ResultAction {
        fun allows(channel: ContactChannel): Boolean = !(messagesOnly && channel == ContactChannel.CALL) &&
            (channel.messenger == null || channel.messenger in messengers)
    }

    data class OpenContact(
        val id: Long,
        val lookupKey: String?,
    ) : ResultAction

    data class OpenContactChannel(
        val number: ContactNumber,
        val channel: ContactChannel,
        val requiresAccess: Boolean,
    ) : ResultAction

    data class OpenAssistant(
        val assistant: SearchServiceDestination.Assistant,
        val text: String,
    ) : ResultAction

    data class CopyAndOpenApp(
        val component: ComponentName,
        val text: String,
    ) : ResultAction

    data class SearchRuStore(
        val url: String,
        val packageName: String? = null,
    ) : ResultAction
}

internal data class OpenAppSetting(val setting: String) : ResultAction
