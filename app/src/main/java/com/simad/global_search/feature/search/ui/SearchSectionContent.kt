package com.simad.global_search.feature.search.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchSectionAction
import com.simad.global_search.feature.search.ui.layout.SearchSectionLayout

@Composable
internal fun SearchSectionLayout.content(
    columnActions: ColumnSuggestionActions?,
    onConfigureAccess: () -> Unit,
    onAddDraft: () -> Unit,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
): SearchElementsSectionContent {
    val title = stringResource(header.source.title)
    return SearchElementsSectionContent(
        title = title,
        subtitle = if (header.issue == IndexIssue.Unavailable) stringResource(R.string.search_source_failed) else null,
        usesTiles = usesTiles,
        columnSuggestion = columnActions?.let { actions -> { ColumnSuggestionCard(header.source, actions) } },
        entries = visualItems,
        appEdgeId = keyboardResults.takeIf { header.source == SearchSource.APPS && it.size == AppGrid.COLUMNS }?.last()?.id,
        headerAction = when (section.action) {
            is SearchSectionAction.Access -> {
                val label = stringResource(
                    if (section.action.action == SearchAccessAction.Enable) R.string.search_access_enable else R.string.search_access_configure,
                )
                SearchSectionActionSpec(
                    label = label,
                    description = stringResource(R.string.search_access_source_action, label, title),
                    onClick = onConfigureAccess,
                )
            }

            SearchSectionAction.AddDraft -> {
                SearchSectionActionSpec(
                    label = stringResource(R.string.more_results),
                    description = stringResource(R.string.add_calculation),
                    onClick = onAddDraft,
                )
            }

            is SearchSectionAction.More -> {
                SearchSectionActionSpec(
                    label = stringResource(R.string.more_results),
                    description = stringResource(R.string.more_results_in_source, title),
                    enabled = section.action.enabled,
                    pending = section.pending,
                    onLongClickLabel = if (section.action.canCollapse) stringResource(R.string.fewer_results_in_source, title) else null,
                    onLongClick = onCollapse.takeIf { section.action.canCollapse },
                    onClick = onExpand,
                )
            }

            is SearchSectionAction.Collapse -> {
                SearchSectionActionSpec(
                    label = stringResource(R.string.fewer_results),
                    description = stringResource(R.string.fewer_results_in_source, title),
                    enabled = section.action.enabled,
                    pending = section.pending,
                    onClick = onCollapse,
                )
            }

            null -> {
                null
            }
        },
        footerAction = footer?.let {
            SearchSectionActionSpec(
                label = stringResource(R.string.collapse_section, title),
                description = stringResource(R.string.collapse_at_end, title),
                enabled = (section.action as? SearchSectionAction.Collapse)?.enabled == true,
                pending = section.pending,
                onClick = onCollapse,
            )
        },
    )
}
