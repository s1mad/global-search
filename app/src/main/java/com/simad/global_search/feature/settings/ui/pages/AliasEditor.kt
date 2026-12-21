package com.simad.global_search.feature.settings.ui.pages

import android.content.ComponentName
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.EditorPrimaryAction
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.components.SettingsTextField
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppTileIcon
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.navigation.LocalScreenActive
import com.simad.global_search.ui.navigation.LocalScreenReceivingInput
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun AppAliasesPage(
    destination: SettingsDestination.EditAliases,
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
) {
    val app = state.device.apps.find { it.component.flattenToString() == destination.componentId }
        ?: ComponentName.unflattenFromString(destination.componentId)?.let {
            AppEntry(component = it, label = destination.label, localeLabels = emptyMap())
        }
    if (app == null) {
        SettingsPageLayout(title = stringResource(R.string.alternative_names), onBack = onBack, inputPage = true) {}
        return
    }
    AliasEditor(
        app = app,
        values = state.preferences.aliases[app.component.packageName].orEmpty(),
        onBack = onBack,
        onNamesChanged = { onEvent(SettingsEvent.Aliases(packageName = app.component.packageName, names = it)) },
    )
}

@Composable
private fun AliasEditor(
    app: AppEntry,
    values: List<String>,
    onBack: () -> Unit,
    onNamesChanged: (List<String>) -> Unit,
) {
    var draft by rememberSaveable(app.component, stateSaver = AliasDraft.Saver) {
        mutableStateOf(AliasDraft.open(values))
    }
    var focusedId by rememberSaveable(app.component) {
        mutableStateOf(draft.fields.lastOrNull { it.text.isBlank() }?.id)
    }
    var requestedFocus by remember(app.component) { mutableStateOf(focusedId) }
    val receivingInput = LocalScreenReceivingInput.current
    val active = LocalScreenActive.current || receivingInput
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    fun focusField(id: Int?) {
        if (id == null) focusedId = null
        requestedFocus = id
        if (id != null) {
            val index = draft.fields.indexOfFirst { it.id == id }
            val listIndex = draft.fields.lastIndex - index + if (draft.canAddEmpty) 1 else 0
            if (listState.layoutInfo.visibleItemsInfo.none { it.key == id }) listState.requestScrollToItem(listIndex)
        }
    }
    SettingsPageLayout(
        title = stringResource(R.string.alternative_names),
        onBack = onBack,
        inputPage = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = AppDimensions.AliasAppHeaderInset,
                vertical = AppDimensions.SettingsHeaderGap,
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.ScreenInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTileIcon(component = app.component, size = scaledIconSize(AppDimensions.BadgeSize, AppDimensions.BadgeSize + AppDimensions.CardInset))
            AnimatedText(
                text = app.label,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsGroupGap, Alignment.Bottom),
            contentPadding = PaddingValues(
                start = AppDimensions.SettingsSideInset,
                end = AppDimensions.SettingsSideInset,
                top = AppDimensions.BottomSpacing,
            ),
        ) {
            if (draft.canAddEmpty) {
                item(key = "add_alias") {
                    FilledTonalButton(
                        onClick = {
                            draft = draft.addEmpty()
                            focusField(draft.fields.last().id)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (animationsEnabled(AnimationType.APPEARANCE)) Modifier.animateItem(placementSpec = AppMotion.spatial()) else Modifier,
                            ).heightIn(min = AppDimensions.ActionMinHeight),
                    ) {
                        AnimatedText(text = stringResource(R.string.add_a_name))
                    }
                }
            }
            val fields = draft.fields.asReversed()
            itemsIndexed(
                items = fields,
                key = { _, field -> field.id },
            ) { index, field ->
                val focus = remember { FocusRequester() }
                var isFocused by remember { mutableStateOf(false) }
                var input by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue(field.text))
                }

                fun update(value: TextFieldValue) {
                    if (value.text == input.text) {
                        input = value
                        return
                    }
                    val before = draft.nextId
                    draft = draft.edit(field.id, value.text, focusedId)
                    val text = draft.fields.firstOrNull { it.id == field.id }?.text ?: value.text
                    input = value.copy(text = text)
                    onNamesChanged(draft.fields.map(AliasInput::text))
                    if (draft.nextId != before) listState.requestScrollToItem(index = 0)
                }
                SettingsTextField(
                    value = input,
                    onValueChange = ::update,
                    focusRequester = focus,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = {
                        val index = draft.fields.indexOfFirst { it.id == field.id }
                        draft.fields.getOrNull(index + 1)?.let { focusField(it.id) }
                    }),
                    modifier = Modifier
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (isFocused) focusedId = field.id
                        }.then(
                            if (animationsEnabled(AnimationType.APPEARANCE)) {
                                Modifier.animateItem(fadeInSpec = tween(110), fadeOutSpec = tween(85), placementSpec = AppMotion.spatial())
                            } else {
                                Modifier
                            },
                        ),
                    placeholder = stringResource(R.string.alias_placeholder),
                    clearDescription = stringResource(R.string.alias_remove_field, fields.size - index),
                    onClear = {
                        if (draft.fields.any { it.id == field.id }) {
                            val wasFocused = isFocused
                            draft = draft.remove(field.id)
                            onNamesChanged(draft.fields.map(AliasInput::text))
                            if (wasFocused) {
                                focusField(draft.fields.lastOrNull { it.text.isBlank() }?.id)
                            } else {
                                if (focusedId == field.id) focusedId = null
                                if (requestedFocus == field.id) requestedFocus = null
                            }
                        }
                    },
                )
                LaunchedEffect(active, requestedFocus) {
                    if (active && requestedFocus == field.id) {
                        if (focus.requestFocus()) {
                            input = input.copy(selection = TextRange(input.text.length), composition = null)
                            keyboard?.show()
                            requestedFocus = null
                        }
                    }
                }
            }
        }

        EditorPrimaryAction(
            label = stringResource(R.string.alias_done),
            onClick = onBack,
        )
    }
}
