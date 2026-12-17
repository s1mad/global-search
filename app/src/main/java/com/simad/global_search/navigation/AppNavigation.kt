package com.simad.global_search.navigation

import androidx.activity.compose.ReportDrawn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.feature.defaultsearch.DefaultSearchDialogHost
import com.simad.global_search.feature.defaultsearch.DefaultSearchTarget
import com.simad.global_search.feature.defaultsearch.DefaultSearchViewModel
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.ui.SearchRoute
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.navigation.aliasDestination
import com.simad.global_search.feature.settings.ui.SettingsRoute
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.navigation.AnimatedPageHost

@Composable
internal fun AppNavigation(
    launch: SearchLaunchRequest,
    opensSettings: Boolean,
    onAccessRequest: (SearchAccessRequest) -> Unit,
    defaultSearch: DefaultSearchViewModel,
    onOpenDefaultSearchSettings: (DefaultSearchTarget) -> Boolean,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val backStack = key(launch.id) {
        if (opensSettings) {
            rememberNavBackStack(AppNavigationSavedState, AppPage.SEARCH, SettingsEntry())
        } else {
            rememberNavBackStack(AppNavigationSavedState, AppPage.SEARCH)
        }
    }
    val settingsOpen = backStack.last() != AppPage.SEARCH
    val defaultSearchDialog by defaultSearch.state.collectAsStateWithLifecycle()
    val shownDialog = defaultSearchDialog?.takeIf { it.sessionId == launch.id }

    fun canInteractWithSearch(): Boolean = defaultSearch.isCurrent(launch.id) && defaultSearch.state.value?.sessionId != launch.id

    fun openSettings(
        target: String? = null,
        alias: AppEntry? = null,
    ) {
        if (backStack.lastOrNull() != AppPage.SEARCH) return
        keyboard?.hide()
        focusManager.clearFocus()
        backStack.add(
            SettingsEntry(
                destination = alias?.aliasDestination() ?: SettingsDestination.Page(section = SettingsCatalog.pageFor(target, supportsSharedStorage = SharedStorageAccess.canRequest(context)) ?: SettingsSection.MAIN),
                targetSettingId = target,
            ),
        )
    }

    AnimatedPageHost(
        backStack = backStack,
        sessionId = launch.id,
        entryDecorators = listOf(rememberViewModelStoreNavEntryDecorator()),
    ) { page, goBack ->
        when (page) {
            AppPage.SEARCH -> {
                SearchRoute(
                    launch = launch,
                    active = !settingsOpen,
                    interactionsBlocked = shownDialog != null,
                    canInteract = ::canInteractWithSearch,
                    onAccessRequest = onAccessRequest,
                    onNavigateToSettings = { openSettings(target = it) },
                    onEditAliases = { openSettings(alias = it) },
                )
            }

            is SettingsEntry -> {
                ReportDrawn()
                SettingsRoute(
                    onDismiss = goBack,
                    onAccessRequest = onAccessRequest,
                    onOpenDefaultSearch = { defaultSearch.openFromSettings(launch.id) },
                    initialDestination = page.destination,
                    targetSetting = page.targetSettingId,
                )
            }

            AppPage.SETTINGS -> {
                ReportDrawn()
                SettingsRoute(onDismiss = goBack, onAccessRequest = onAccessRequest, onOpenDefaultSearch = { defaultSearch.openFromSettings(launch.id) })
            }
        }
    }
    shownDialog?.let { dialog ->
        DefaultSearchDialogHost(
            dialog = dialog,
            onDismiss = { defaultSearch.dismiss(launch.id) },
            onOpenSettings = { target -> defaultSearch.openManualSettings(dialog.sessionId, target, dialog.extra, onOpenDefaultSearchSettings) },
        )
    }
}
