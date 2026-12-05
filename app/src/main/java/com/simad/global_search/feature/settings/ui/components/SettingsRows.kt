package com.simad.global_search.feature.settings.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.catalog.SettingsText
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.ui.theme.AppDimensions

internal class SettingsRow(
    val item: SettingsItem,
    val key: String = item.id,
    val title: SettingsText = item.title,
    val searchable: Boolean = true,
    val subtitle: @Composable SettingsBindings.() -> String? = { null },
    @StringRes val help: Int? = null,
    val leading: (@Composable SettingsBindings.() -> Unit)? = null,
    action: (@Composable SettingsBindings.() -> SettingsElementAction)? = null,
) {
    val target: SettingsItem? get() = item.takeIf { searchable }

    val action: @Composable SettingsBindings.() -> SettingsElementAction = action ?: run {
        val destination = requireNotNull(item.destination)
        val navigate: @Composable SettingsBindings.() -> SettingsElementAction = {
            SettingsElementAction.Chevron { onNavigate(SettingsDestination.Page(destination)) }
        }
        navigate
    }
}

internal fun SettingsListScope.settingsGroup(
    separated: Boolean = false,
    singleChoice: Boolean = false,
    rows: MutableList<SettingsRow>.() -> Unit,
) {
    val group = buildList(rows)
    block { group.bind(it, separated, singleChoice) }
}

internal fun List<SettingsRow>.bind(
    bindings: SettingsBindings,
    separated: Boolean,
    singleChoice: Boolean,
    groupKey: String? = null,
): List<SettingsListScope.Item> {
    val visible = filter { it.item.isAvailable(bindings.supportsSharedStorage) }
    if (visible.isEmpty()) return emptyList()
    if (singleChoice) {
        return listOf(
            settingsListItem(
                key = groupKey ?: "radio:${visible.first().key}",
                separated = separated,
                targets = visible.mapNotNull { it.target },
            ) {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
                ) {
                    visible.forEachIndexed { index, row ->
                        key(row.key) {
                            row.Content(bindings, SettingsElementShape.inGroup(index, visible.size))
                        }
                    }
                }
            },
        )
    }
    return visible.mapIndexed { index, row ->
        settingsListItem(
            key = row.key,
            separated = separated && index == 0,
            contentType = "settingsElement",
            targets = listOfNotNull(row.target),
        ) {
            row.Content(bindings, SettingsElementShape.inGroup(index, visible.size))
        }
    }
}

@Composable
private fun SettingsRow.Content(
    bindings: SettingsBindings,
    shape: SettingsElementShape,
) {
    val id = target?.id
    val label = title.resolve(LocalContext.current)
    val highlight = id?.let { settingsTargetHighlight(it) }
    val modifier = id?.let { Modifier.settingsTarget(it) } ?: Modifier
    SettingsElement(
        title = label,
        subtitle = subtitle(bindings),
        action = action(bindings),
        shape = shape,
        highlight = highlight,
        modifier = modifier,
        leading = leading?.let { content -> { content(bindings) } },
        accessory = help?.let { resource -> { SettingsHelpButton(title = label, text = stringResource(resource)) } },
    )
}
