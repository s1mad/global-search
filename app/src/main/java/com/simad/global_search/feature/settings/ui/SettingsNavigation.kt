package com.simad.global_search.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.rememberNavBackStack
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.navigation.ServiceEditorDestination
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.ImportedAccessItem
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.InstalledAppPicker
import com.simad.global_search.feature.settings.ui.components.SettingsPageLayout
import com.simad.global_search.feature.settings.ui.pages.AppAliasesPage
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import com.simad.global_search.feature.settings.ui.services.ServiceDetails
import com.simad.global_search.feature.settings.ui.services.ServiceEditor
import com.simad.global_search.feature.settings.ui.services.rememberServiceEditorEntry
import com.simad.global_search.ui.components.InfoDialog
import com.simad.global_search.ui.navigation.AnimatedPageHost
import com.simad.global_search.ui.navigation.LocalScreenActive
import kotlinx.coroutines.flow.first

@Composable
internal fun SettingsNavigation(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onDismiss: () -> Unit,
    onSystemAction: (SettingsSystemAction) -> Unit,
    initialDestination: SettingsDestination = SettingsDestination.Page(SettingsSection.MAIN),
    targetSetting: String? = null,
) {
    val path = (initialDestination as? SettingsDestination.Page)?.let {
        SettingsCatalog.pathTo(it.section).map(SettingsDestination::Page)
    } ?: listOf(initialDestination)
    val backStack = rememberNavBackStack(*path.toTypedArray())
    val review = state.editor.pendingImport as? SettingsImport.Ready
    LaunchedEffect(review != null) {
        if (review != null) {
            if (backStack.last() != SettingsDestination.ImportReview) backStack.add(SettingsDestination.ImportReview)
            snapshotFlow { backStack.lastOrNull() }.first { it != SettingsDestination.ImportReview }
            onEvent(SettingsEvent.DismissSettingsImport)
        }
    }
    LaunchedEffect(state.editor.importAccess != null) {
        if (state.editor.importAccess != null) {
            if (backStack.last() != SettingsDestination.ImportAccess) backStack.add(SettingsDestination.ImportAccess)
            snapshotFlow { backStack.lastOrNull() }.first { it != SettingsDestination.ImportAccess }
            onEvent(SettingsEvent.FinishImportedAccess)
        }
    }
    val editorDestination = backStack.lastOrNull { it is ServiceEditorDestination } as? ServiceEditorDestination
    val editor = editorDestination?.let { rememberServiceEditorEntry(destination = it, state = state) }
    var confirmDiscard by rememberSaveable(editorDestination) { mutableStateOf(false) }
    val interceptEditorBack = editor?.hasNonEmptyChanges == true && backStack.last() == editorDestination
    AnimatedPageHost(
        backStack = backStack,
        onRootBack = onDismiss,
        onInterceptSystemBack = if (interceptEditorBack) ({ confirmDiscard = true }) else null,
        transferInputDuringTransition = { _, to -> to is SettingsDestination.EditAliases },
    ) { route, animatedBack ->
        fun navigate(destination: SettingsDestination) {
            if (route == backStack.lastOrNull() && destination != route) backStack.add(destination)
        }

        when (val destination = route as SettingsDestination) {
            SettingsDestination.ImportReview -> {
                val initialReview = remember { review }
                val visibleReview = review ?: initialReview
                LaunchedEffect(review == null) {
                    if (review == null && state.editor.importAccess == null && route == backStack.lastOrNull()) animatedBack()
                }
                if (visibleReview != null) {
                    SettingsImportPage(
                        state = state,
                        review = visibleReview,
                        onBack = animatedBack,
                        onApply = { if (review != null) onEvent(SettingsEvent.ImportSettings(review)) },
                    )
                }
            }

            SettingsDestination.ImportAccess -> {
                val active = LocalScreenActive.current
                LaunchedEffect(active) {
                    if (active && backStack.lastOrNull() == route && backStack.getOrNull(backStack.lastIndex - 1) == SettingsDestination.ImportReview) {
                        backStack.removeAt(backStack.lastIndex - 1)
                    }
                }
                val initialAccess = remember { state.editor.importAccess }
                val visibleAccess = state.editor.importAccess ?: initialAccess
                LaunchedEffect(visibleAccess) {
                    if (visibleAccess == null && route == backStack.lastOrNull()) animatedBack()
                }
                if (visibleAccess != null) {
                    SettingsImportAccessPage(
                        state = state,
                        access = visibleAccess,
                        onBack = animatedBack,
                        onRequest = { item ->
                            when (item) {
                                is ImportedAccessItem.Folder -> onSystemAction(SettingsSystemAction.SelectImportFolder(item.uri))
                                is ImportedAccessItem.Source -> onSystemAction(SettingsSystemAction.GrantImportedSource(item))
                            }
                        },
                    )
                }
            }

            is SettingsDestination.EditAliases -> {
                AppAliasesPage(
                    destination = destination,
                    state = state,
                    onEvent = onEvent,
                    onBack = animatedBack,
                )
            }

            is ServiceEditorDestination -> {
                val draft = editor?.takeIf { editorDestination == destination }
                if (draft == null) {
                    SettingsPageLayout(title = stringResource(R.string.search_service_editor), onBack = animatedBack) {}
                } else {
                    ServiceEditor(
                        draft = draft,
                        selectedApp = draft.service.takeIf { draft.opensApp && it.destination.valid }?.let(state::present),
                        originalApp = draft.original?.takeIf { draft.opensApp }?.let(state::present),
                        onChooseApp = {
                            if (destination is SettingsDestination.EditService) {
                                navigate(SettingsDestination.PickServiceApp(editor = destination))
                            }
                        },
                        onBack = {
                            if (draft.hasNonEmptyChanges) confirmDiscard = true else animatedBack()
                        },
                        onSave = {
                            onEvent(SettingsEvent.SaveService(it))
                            animatedBack()
                        },
                        onRemove = {
                            draft.original?.id?.let { onEvent(SettingsEvent.RemoveService(it)) }
                            animatedBack()
                        },
                    )
                    if (confirmDiscard && LocalScreenActive.current && route == backStack.last()) {
                        InfoDialog(
                            title = stringResource(R.string.confirm_discard_service),
                            text = stringResource(R.string.confirm_discard_service_message),
                            dismiss = { confirmDiscard = false },
                            confirmLabel = stringResource(R.string.discard_draft),
                            confirm = animatedBack,
                            overKeyboard = true,
                        )
                    }
                }
            }

            is SettingsDestination.ServiceDetails -> {
                ServiceDetails(id = destination.id, state = state, onEvent = onEvent, onBack = animatedBack)
            }

            is SettingsDestination.PickServiceApp -> {
                val active = LocalScreenActive.current
                var selected by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(selected) {
                    if (selected && route == backStack.lastOrNull()) animatedBack()
                }
                InstalledAppPicker(
                    title = R.string.choose_search_app,
                    state = state,
                    onAppSelected = { app ->
                        if (active && !selected && route == backStack.lastOrNull()) {
                            when {
                                destination.editor == null -> {
                                    selected = true
                                    onEvent(SettingsEvent.AddAppService(SearchServiceDestination.App(app.component.flattenToString())))
                                }

                                editorDestination == destination.editor && editor != null -> {
                                    selected = true
                                    editor.chosenAppComponent = app.component.flattenToString()
                                }
                            }
                        }
                    },
                    onBack = animatedBack,
                    excludedApps = state.excludedServiceApps(destination.editor?.id),
                )
            }

            is SettingsDestination.Page -> {
                val target = targetSetting.takeIf { destination == initialDestination }
                when (val page = SettingsGraph.definition(destination.section)) {
                    is SettingsPage.AppPicker -> InstalledAppPicker(
                        title = page.title,
                        state = state,
                        onAppSelected = { navigate(page.destinationFor(it)) },
                        onBack = animatedBack,
                    )

                    is SettingsPage.ListPage -> SettingsListDestination(
                        state = state,
                        page = page,
                        onEvent = onEvent,
                        onNavigate = ::navigate,
                        onBack = animatedBack,
                        targetSetting = target,
                        onSystemAction = onSystemAction,
                    )
                }
            }
        }
    }
}
