package com.simad.global_search.feature.search.ui.menus

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.feature.search.execution.ContactMenuChoices
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.ContextMenuTitleIcon

private sealed interface ContactMenuPage {
    data class Channel(val channel: ContactChannel) : ContactMenuPage

    data object CopyNumber : ContactMenuPage
}

@Composable
internal fun ContactResultMenu(
    choices: ContactMenuChoices,
    numbersToCopy: List<ContactNumber>,
    title: String,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelect: (ResultChoice) -> Unit,
) {
    val channels = (choices as? ContactMenuChoices.Channels)?.values.orEmpty()
    val dialNumbers = (choices as? ContactMenuChoices.Numbers)?.values.orEmpty()
    var page by remember(choices, numbersToCopy, expanded) { mutableStateOf<ContactMenuPage?>(null) }
    val back = {
        if (page != null) page = null else onDismiss()
    }

    val options = when (val currentPage = page) {
        null -> {
            buildList {
                for ((channel, available) in channels) {
                    val label = stringResource(channel.titleResource)
                    val choice = available.singleOrNull()
                    val copies = choice?.copiesNumber == true
                    add(
                        ContextMenuOption(
                            title = if (copies) stringResource(R.string.open_messenger, label) else label,
                            subtitle = if (copies) stringResource(R.string.messenger_copies_number) else null,
                            leadingIcon = { ContactMenuIcon(channel) },
                            onClick = {
                                if (choice == null) {
                                    page = ContactMenuPage.Channel(channel)
                                } else {
                                    onSelect(ResultChoice.Contact(choice.number, channel))
                                }
                            },
                        ),
                    )
                }
                if (dialNumbers.isNotEmpty()) {
                    add(
                        ContextMenuOption(
                            title = stringResource(R.string.contact_call),
                            icon = R.drawable.symbol_call,
                            onClick = {
                                val number = dialNumbers.singleOrNull()
                                if (number == null) {
                                    page = ContactMenuPage.Channel(ContactChannel.CALL)
                                } else {
                                    onSelect(ResultChoice.DialNumber(number))
                                }
                            },
                        ),
                    )
                }
                if (numbersToCopy.isNotEmpty()) {
                    add(
                        ContextMenuOption(
                            title = stringResource(R.string.copy_phone),
                            icon = R.drawable.symbol_content_copy,
                            onClick = {
                                val number = numbersToCopy.singleOrNull()
                                if (number == null) {
                                    page = ContactMenuPage.CopyNumber
                                } else {
                                    onSelect(ResultChoice.CopyContactNumber(number.copyText))
                                }
                            },
                        ),
                    )
                }
            }
        }

        ContactMenuPage.CopyNumber -> {
            numbersToCopy.map { number ->
                ContextMenuOption(
                    title = number.display,
                    onClick = { onSelect(ResultChoice.CopyContactNumber(number.copyText)) },
                )
            }
        }

        is ContactMenuPage.Channel -> {
            val channel = currentPage.channel
            if (choices is ContactMenuChoices.Numbers) {
                dialNumbers.map { number ->
                    ContextMenuOption(
                        title = number,
                        onClick = { onSelect(ResultChoice.DialNumber(number)) },
                    )
                }
            } else {
                channels[channel].orEmpty().map { choice ->
                    ContextMenuOption(
                        title = if (choice.copiesNumber) stringResource(R.string.copy_contact_number, choice.number.display) else choice.number.display,
                        onClick = { onSelect(ResultChoice.Contact(choice.number, channel)) },
                    )
                }
            }
        }
    }
    val visibleOptions = if (page == null) {
        options
    } else {
        listOf(
            ContextMenuOption(
                title = stringResource(R.string.back),
                leadingIcon = { AppSymbol(painter = painterResource(R.drawable.symbol_arrow_back), contentDescription = null, size = 20.dp) },
                onClick = back,
            ),
        ) + options
    }
    ContextMenuDialog(
        expanded = expanded,
        title = title,
        onDismiss = onDismiss,
        onBack = back,
        titleLeading = {
            ContextMenuTitleIcon { AppSymbol(painter = painterResource(R.drawable.symbol_call), contentDescription = null) }
        },
        options = visibleOptions,
        dismissOnSelection = false,
    )
}

private val ContactChannel.titleResource: Int
    get() = when (this) {
        ContactChannel.CALL -> R.string.contact_call
        ContactChannel.SMS -> R.string.contact_sms
        ContactChannel.TELEGRAM -> R.string.contact_telegram
        ContactChannel.MAX -> R.string.messenger_max
        ContactChannel.WHATSAPP -> R.string.contact_whatsapp
    }

@Composable
private fun ContactMenuIcon(channel: ContactChannel) {
    when (channel) {
        ContactChannel.CALL -> AppSymbol(painter = painterResource(R.drawable.symbol_call), contentDescription = null)
        ContactChannel.SMS -> AppSymbol(painter = painterResource(R.drawable.symbol_sms), contentDescription = null)
        ContactChannel.TELEGRAM -> AppSymbol(painter = painterResource(R.drawable.symbol_send), contentDescription = null)
        ContactChannel.MAX, ContactChannel.WHATSAPP -> AppSymbol(painter = painterResource(R.drawable.symbol_chat_bubble_outline), contentDescription = null)
    }
}
