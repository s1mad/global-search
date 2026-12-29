package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.components.SettingsActions
import com.simad.global_search.ui.theme.AppDimensions

internal class SettingsBindings(
    val state: SettingsUiState,
    val supportsSharedStorage: Boolean,
    val onEvent: (SettingsEvent) -> Unit = {},
    val onNavigate: (SettingsDestination) -> Unit = {},
    val onSystemAction: (SettingsSystemAction) -> Unit = {},
    val onResetIconsClick: () -> Unit = {},
    val onClearActivityClick: (SettingsEvent.ClearActivity) -> Unit = {},
    val onFolderRemoveClick: (String) -> Unit = {},
) {
    val preferences get() = state.preferences
    val device get() = state.device
}

internal class SettingsListScope {
    internal class Item(
        val key: String,
        val contentType: String,
        val targets: List<SettingsItem>,
        val reorderable: Boolean,
        val content: @Composable () -> Unit,
    )

    private val blocks = mutableListOf<(SettingsBindings) -> List<Item>>()

    fun bind(bindings: SettingsBindings): List<Item> = blocks.flatMap { it(bindings) }

    fun block(bind: (SettingsBindings) -> List<Item>) {
        blocks += bind
    }

    fun dynamicBlock(build: SettingsListScope.(SettingsBindings) -> Unit) {
        block { bindings ->
            SettingsListScope().apply { build(bindings) }.bind(bindings)
        }
    }

    fun settingsBlock(
        key: String,
        separated: Boolean = false,
        targets: List<SettingsItem> = emptyList(),
        reorderable: Boolean = false,
        content: @Composable SettingsBindings.() -> Unit,
    ) {
        block { bindings ->
            listOf(settingsListItem(key, separated, targets = targets, reorderable = reorderable) { content(bindings) })
        }
    }

    fun actions(
        key: String,
        onSecondary: (SettingsBindings.() -> Unit)? = null,
        onPrimary: SettingsBindings.() -> Unit,
        separated: Boolean = false,
        modifier: Modifier = Modifier,
    ) {
        val secondaryItem = onSecondary?.let { SettingsCatalog.item("$key:secondary") }
        val primaryItem = SettingsCatalog.item("$key:primary")
        settingsBlock(key = key, separated = separated, targets = listOfNotNull(secondaryItem, primaryItem)) {
            val context = LocalContext.current
            SettingsActions(
                secondary = secondaryItem?.title?.resolve(context),
                primary = primaryItem.title.resolve(context),
                onSecondary = { onSecondary?.invoke(this) },
                onPrimary = { onPrimary() },
                modifier = modifier,
                secondaryModifier = { shape -> Modifier.settingsTarget(requireNotNull(secondaryItem).id, shape) },
                primaryModifier = { shape -> Modifier.settingsTarget(primaryItem.id, shape) },
            )
        }
    }
}

internal fun settingsListItem(
    key: String,
    separated: Boolean,
    contentType: String = "settingsBlock",
    targets: List<SettingsItem>,
    reorderable: Boolean = false,
    content: @Composable () -> Unit,
) = SettingsListScope.Item(key, contentType, targets, reorderable) {
    if (separated) {
        Box(modifier = Modifier.fillMaxWidth().padding(top = AppDimensions.SettingsGroupGap - AppDimensions.SettingsRowGap)) {
            content()
        }
    } else {
        content()
    }
}

internal fun SettingsBindings.requestAccess(
    source: SearchSource,
    purpose: AccessPurpose,
) {
    onSystemAction(SettingsSystemAction.Access(SearchAccessRequest(source, purpose)))
}
