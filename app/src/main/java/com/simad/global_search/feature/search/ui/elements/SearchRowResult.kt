package com.simad.global_search.feature.search.ui.elements

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchRowBadge
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.ui.icons.FileSearchBadge
import com.simad.global_search.feature.search.ui.icons.fileSearchIconResource
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.presentation.formattedForDisplay
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.ContextMenuTitleIcon
import com.simad.global_search.ui.components.GlobalSearchMark
import com.simad.global_search.ui.theme.AppDimensions
import java.util.Date

@Composable
internal fun SearchRowResult(
    resultId: String,
    card: SearchRowCard,
    variant: SearchElementVariant,
    shape: SearchElementShape,
    selected: Boolean,
    onAction: (ResultChoice) -> Unit,
    modifier: Modifier = Modifier,
    resultQuery: String? = null,
) {
    val menu = card.menu
    val title = card.title.localized()
    var expanded by remember(resultId, menu) { mutableStateOf(false) }
    SearchElement(
        variant = variant,
        shape = shape,
        title = title,
        copied = card.badge == SearchRowBadge.Copied,
        resultQuery = resultQuery,
        subtitle = card.subtitle?.localized(),
        caption = if (variant == SearchElementVariant.Row) card.caption?.localized() else null,
        selected = selected,
        preserveGroupShape = card.preserveGridShape && variant == SearchElementVariant.Grid,
        shrinkSubtitleToFit = card.shrinkSubtitleToFit,
        subtitleMatches = card.subtitleMatches,
        onClick = { onAction(ResultChoice.Default) },
        onLongClick = menu?.let { { expanded = true } },
        onLongClickLabel = menu?.let { stringResource(it.label) },
        leading = { RowBadge(card.badge, resultQuery = resultQuery) },
        modifier = modifier,
    )
    if (menu != null) {
        key(resultId) {
            ContextMenuDialog(
                expanded = expanded,
                options = menu.options.map { option ->
                    ContextMenuOption(title = option.title.localized(), icon = option.icon) { onAction(option.choice) }
                },
                onDismiss = { expanded = false },
                title = title,
                titleLeading = { ContextMenuTitleIcon { RowBadge(menu.badge, menu = true) } },
            )
        }
    }
}

@Composable
private fun SearchCardText.localized(): String = when (this) {
    is SearchCardText.Plain -> {
        text
    }

    is SearchCardText.Localized -> {
        stringResource(id)
    }

    is SearchCardText.Timestamp -> {
        val locale = LocalConfiguration.current.locales[0]
        val date = Date(epochMillis)
        val day = java.text.DateFormat
            .getDateInstance(java.text.DateFormat.SHORT, locale)
            .format(date)
        val time = DateFormat.getTimeFormat(LocalContext.current).format(date)
        stringResource(R.string.sms_timestamp, day, time)
    }

    is SearchCardText.Phone -> {
        val text = number.formattedForDisplay(LocalConfiguration.current.locales[0].country)
        if (format == null) text else stringResource(format, text)
    }
}

@Composable
private fun RowBadge(
    badge: SearchRowBadge,
    menu: Boolean = false,
    resultQuery: String? = null,
) {
    when (badge) {
        is SearchRowBadge.File -> {
            val icon = badge.category.fileSearchIconResource
            if (menu) {
                Icon(painterResource(icon), contentDescription = null)
            } else {
                FileSearchBadge(icon = icon, extension = badge.extension)
            }
        }

        is SearchRowBadge.Icon -> {
            Icon(
                painter = painterResource(badge.id),
                contentDescription = null,
                modifier = if (badge.command) Modifier.size(AppDimensions.MenuActionIconSize) else Modifier,
            )
        }

        is SearchRowBadge.Text -> {
            AnimatedText(text = badge.text, style = MaterialTheme.typography.labelLarge, crossfadeKey = resultQuery)
        }

        SearchRowBadge.Copied -> {
            Icon(painterResource(R.drawable.symbol_check), contentDescription = null)
        }

        SearchRowBadge.GlobalSearch -> {
            GlobalSearchMark(modifier = Modifier.fillMaxSize())
        }
    }
}
