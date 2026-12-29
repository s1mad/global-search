package com.simad.global_search.feature.settings.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.simad.global_search.R
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchRowBadge
import com.simad.global_search.feature.search.ui.elements.RowBadge
import com.simad.global_search.feature.search.ui.elements.SearchElement
import com.simad.global_search.feature.search.ui.elements.SearchElementVariant
import com.simad.global_search.feature.search.ui.elements.localized
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.ui.components.rankStartsAtLayoutStart
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.LocalLeftHanded
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animationsEnabled
import java.time.Instant

@Composable
internal fun ColumnPreviewSetting(
    item: SettingsItem,
    source: SearchSource,
    count: Int,
    onChange: (Int) -> Unit,
) {
    val (first, second) = when (source) {
        SearchSource.CONTACTS -> R.string.preview_contact_first to R.string.preview_contact_second
        SearchSource.FILES -> R.string.preview_file_first to R.string.preview_file_second
        SearchSource.SMS -> R.string.preview_contact_first to R.string.preview_contact_second
        SearchSource.SETTINGS -> R.string.settings_search_and_results to R.string.settings_display_and_controls
        SearchSource.ACTIONS -> R.string.action_open_alarms to R.string.action_open_map
        else -> return
    }
    val grid = count == 2
    val description = stringResource(if (grid) R.string.column_preview_two else R.string.column_preview_one, stringResource(source.title))
    val preview = Modifier.clearAndSetSemantics { contentDescription = description }
    val spacing = Arrangement.spacedBy(AppDimensions.ItemGap)

    Column(modifier = Modifier.settingsTarget(item.id), verticalArrangement = spacing) {
        SettingsElement(
            title = item.title.resolve(LocalContext.current),
            action = SettingsElementAction.Switch(grid) { onChange(if (it) 2 else 1) },
            shape = SettingsElementShape.TopEdge,
            highlight = settingsTargetHighlight(item.id),
        )
        if (animationsEnabled(AnimationType.PANELS)) {
            val transition = updateTransition(targetState = grid, label = "Column preview")
            TrackLayoutReflow(transition.isRunning)
            transition.AnimatedContent(
                modifier = preview,
                transitionSpec = {
                    (fadeIn(tween(durationMillis = 120, delayMillis = 80)) togetherWith fadeOut(tween(durationMillis = 120)))
                        .using(SizeTransform { _, _ -> AppMotion.spatial() })
                },
            ) { displayed -> ColumnExamples(source, first, second, displayed) }
        } else {
            Box(modifier = preview) { ColumnExamples(source, first, second, grid) }
        }
    }
}

@Composable
private fun ColumnExamples(
    source: SearchSource,
    first: Int,
    second: Int,
    grid: Boolean,
) {
    val spacing = Arrangement.spacedBy(AppDimensions.ItemGap)

    @Composable
    fun subtitle(label: Int): String? = when (source) {
        SearchSource.SMS -> stringResource(if (label == first) R.string.preview_sms_first else R.string.preview_sms_second)
        SearchSource.CONTACTS -> if (label == first) "+1 202 555 0112" else "+1 202 555 0146"
        SearchSource.SETTINGS -> stringResource(R.string.app_name)
        else -> null
    }

    @Composable
    fun example(
        index: Int,
        label: Int,
        modifier: Modifier = Modifier,
    ) {
        val title = stringResource(label)
        val neighbor = if (label == first) second else first
        val badge = when (source) {
            SearchSource.CONTACTS -> SearchRowBadge.Text(title.split(' ').joinToString("") { it.take(1) })
            SearchSource.FILES -> SearchRowBadge.File(FileCategory.classify(title, ""), title.substringAfterLast('.').uppercase())
            SearchSource.SETTINGS -> SearchRowBadge.GlobalSearch
            SearchSource.SMS -> SearchRowBadge.Icon(R.drawable.symbol_sms)
            SearchSource.ACTIONS -> SearchRowBadge.Icon(R.drawable.symbol_arrow_forward)
            else -> return
        }
        SearchElement(
            variant = if (grid) SearchElementVariant.Grid else SearchElementVariant.Row,
            shape = when {
                grid && index == 0 -> SearchElementShape.BottomStartEdge
                grid -> SearchElementShape.BottomEndEdge
                index == 0 -> SearchElementShape.Middle
                else -> SearchElementShape.BottomEdge
            },
            title = title,
            neighborTitle = if (grid) stringResource(neighbor) else null,
            neighborSubtitle = if (grid) subtitle(neighbor) else null,
            subtitle = subtitle(label),
            shrinkSubtitleToFit = source == SearchSource.CONTACTS,
            onClick = null,
            modifier = modifier,
            caption = if (!grid && source == SearchSource.SMS) {
                val timestamp = if (label == first) "2025-02-13T14:35:00Z" else "2025-02-13T11:40:00Z"
                SearchCardText.Timestamp(Instant.parse(timestamp).toEpochMilli()).localized()
            } else {
                null
            },
            leading = { RowBadge(badge) },
        )
    }

    if (grid) {
        val startsAtStart = rankStartsAtLayoutStart(LocalLeftHanded.current, LocalLayoutDirection.current)
        Row(horizontalArrangement = spacing) {
            example(0, if (startsAtStart) first else second, Modifier.weight(1f))
            example(1, if (startsAtStart) second else first, Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = spacing) {
            example(0, second)
            example(1, first)
        }
    }
}
