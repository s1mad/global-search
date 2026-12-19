package com.simad.global_search.navigation

import androidx.activity.compose.ReportDrawn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.model.SearchReset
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
    onSearchResetAvailable: (SearchReset?) -> Unit,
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

    fun openSettings(
        target: String? = null,
        alias: AppEntry? = null,
    ) {
        if (backStack.lastOrNull() != AppPage.SEARCH) return
        if (alias == null) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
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
        transferInputDuringTransition = { from, to ->
            (from == AppPage.SEARCH && (to as? SettingsEntry)?.destination is SettingsDestination.EditAliases) ||
                (to == AppPage.SEARCH && (from as? SettingsEntry)?.destination is SettingsDestination.EditAliases)
        },
    ) { page, goBack ->
        when (page) {
            AppPage.SEARCH -> {
                SearchRoute(
                    launch = launch,
                    active = !settingsOpen,
                    onSearchResetAvailable = onSearchResetAvailable,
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
                    initialDestination = page.destination,
                    targetSetting = page.targetSettingId,
                )
            }

            AppPage.SETTINGS -> {
                ReportDrawn()
                SettingsRoute(onDismiss = goBack, onAccessRequest = onAccessRequest)
            }
        }
    }
}
