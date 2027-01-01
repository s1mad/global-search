package com.simad.global_search.feature.search.ui.elements

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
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
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.ContextMenuTitleIcon
import com.simad.global_search.ui.components.GlobalSearchMark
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
    neighbor: SearchRowCard? = null,
) {
    val title = card.title.localized()
    val onClick = { onAction(ResultChoice.Default) }
    var expanded by remember(resultId, card.menu) { mutableStateOf(false) }
    SearchElement(
        variant = variant,
        shape = shape,
        title = title,
        neighborTitle = neighbor?.title?.localized(),
        neighborSubtitle = neighbor?.subtitle?.localized(),
        copied = card.badge == SearchRowBadge.Copied,
        resultQuery = resultQuery,
        subtitle = card.subtitle?.localized(),
        subtitleStartsWithEllipsis = card.subtitle is SearchCardText.FilePath,
        caption = if (variant == SearchElementVariant.Row) card.caption?.localized() else null,
        selected = selected,
        preserveGroupShape = card.preserveGridShape && variant == SearchElementVariant.Grid,
        shrinkSubtitleToFit = card.shrinkSubtitleToFit,
        subtitleMatches = card.subtitleMatches,
        onClick = onClick,
        onLongClick = card.defaultActionOnLongClickLabel?.let { onClick } ?: card.menu?.let { { expanded = true } },
        onLongClickLabel = (card.defaultActionOnLongClickLabel ?: card.menu?.label)?.let { stringResource(it) },
        leading = { RowBadge(card.badge, resultQuery = resultQuery) },
        modifier = modifier,
    )
    if (card.menu != null) {
        key(resultId) {
            ContextMenuDialog(
                expanded = expanded,
                options = card.menu.options.map { option ->
                    ContextMenuOption(title = option.title.localized(), icon = option.icon) { onAction(option.choice) }
                },
                onDismiss = { expanded = false },
                title = title,
                titleLeading = { ContextMenuTitleIcon { RowBadge(card.menu.badge, menu = true) } },
            )
        }
    }
}

@Composable
internal fun SearchCardText.localized(): String = when (this) {
    is SearchCardText.Plain -> {
        text
    }

    is SearchCardText.FilePath -> {
        path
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
internal fun RowBadge(
    badge: SearchRowBadge,
    menu: Boolean = false,
    resultQuery: String? = null,
) {
    when (badge) {
        is SearchRowBadge.File -> {
            if (menu) {
                AppSymbol(painterResource(badge.category.fileSearchIconResource), contentDescription = null)
            } else {
                FileSearchBadge(icon = badge.category.fileSearchIconResource, extension = badge.extension)
            }
        }

        is SearchRowBadge.Icon -> {
            AppSymbol(
                painter = painterResource(badge.id),
                contentDescription = null,
            )
        }

        is SearchRowBadge.Text -> {
            AnimatedText(
                text = badge.text,
                style = MaterialTheme.typography.labelLarge,
                crossfadeKey = resultQuery,
                lineHeight = 1.2.em,
                maxLines = 1,
                textAlign = TextAlign.Center,
                autoSize = with(LocalDensity.current) { TextAutoSize.StepBased(minFontSize = 9.dp.toSp(), maxFontSize = 14.sp) },
            )
        }

        SearchRowBadge.Copied -> {
            AppSymbol(painterResource(R.drawable.symbol_check), contentDescription = null)
        }

        SearchRowBadge.GlobalSearch -> {
            GlobalSearchMark(modifier = Modifier.fillMaxSize())
        }
    }
}
