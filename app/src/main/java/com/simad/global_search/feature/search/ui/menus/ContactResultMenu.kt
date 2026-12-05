package com.simad.global_search.feature.search.ui.menus

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.feature.search.execution.ContactMenuChoices
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.ContextMenuTitleIcon
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun ContactResultMenu(
    choices: ContactMenuChoices,
    title: String,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelect: (ResultChoice) -> Unit,
) {
    val channels = (choices as? ContactMenuChoices.Channels)?.values.orEmpty()
    var selectedChannel by remember(choices, expanded) { mutableStateOf<ContactChannel?>(null) }
    val back = {
        if (selectedChannel != null) selectedChannel = null else onDismiss()
    }
    val channel = selectedChannel
    val options = when {
        channel != null && choices is ContactMenuChoices.Channels -> {
            val backLabel = stringResource(R.string.back)
            listOf(
                ContextMenuOption(
                    title = backLabel,
                    leadingIcon = { Icon(painter = painterResource(R.drawable.symbol_arrow_back), contentDescription = null, modifier = Modifier.size(20.dp)) },
                    onClick = back,
                ),
            ) + channels[channel].orEmpty().map { choice ->
                ContextMenuOption(
                    title = if (choice.copiesNumber) stringResource(R.string.copy_contact_number, choice.number.display) else choice.number.display,
                    onClick = { onSelect(ResultChoice.Contact(choice.number, channel)) },
                )
            }
        }

        choices is ContactMenuChoices.Channels -> {
            channels.map { (item, choices) ->
                val label = stringResource(item.titleResource)
                val choice = choices.singleOrNull()
                val copies = choice?.copiesNumber == true
                ContextMenuOption(
                    title = if (copies) stringResource(R.string.open_messenger, label) else label,
                    subtitle = if (copies) stringResource(R.string.messenger_copies_number) else null,
                    leadingIcon = { ContactMenuIcon(channel = item) },
                    onClick = {
                        if (choice == null) {
                            selectedChannel = item
                        } else {
                            onSelect(ResultChoice.Contact(choice.number, item))
                        }
                    },
                )
            }
        }

        else -> {
            (choices as ContactMenuChoices.Numbers).values.map { number ->
                ContextMenuOption(
                    title = number,
                    onClick = { onSelect(ResultChoice.DialNumber(number)) },
                )
            }
        }
    }
    ContextMenuDialog(
        expanded = expanded,
        title = title,
        onDismiss = onDismiss,
        onBack = back,
        titleLeading = {
            ContextMenuTitleIcon { Icon(painter = painterResource(R.drawable.symbol_call), contentDescription = null) }
        },
        options = options,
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
    val modifier = Modifier.size(AppDimensions.MenuActionIconSize)
    when (channel) {
        ContactChannel.CALL -> Icon(painter = painterResource(R.drawable.symbol_call), contentDescription = null, modifier = modifier)
        ContactChannel.SMS -> Icon(painter = painterResource(R.drawable.symbol_sms), contentDescription = null, modifier = modifier)
        ContactChannel.TELEGRAM -> Icon(painter = painterResource(R.drawable.symbol_send), contentDescription = null, modifier = modifier)
        ContactChannel.MAX, ContactChannel.WHATSAPP -> Icon(painter = painterResource(R.drawable.symbol_chat_bubble_outline), contentDescription = null, modifier = modifier)
    }
}
