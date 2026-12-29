package com.simad.global_search

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.files.FolderPermissions
import com.simad.global_search.data.files.FolderSelectionState
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.FolderSelection
import com.simad.global_search.data.preferences.FolderSelectionStore
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.SearchActivityHistory
import com.simad.global_search.platform.access.AccessAction
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.AccessStage
import com.simad.global_search.platform.access.SearchAccessCoordinator
import com.simad.global_search.platform.access.SearchAccessOperation
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.access.SearchAccessDialogHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 29)
class SearchAccessRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun systemPermissionHintsNeverShowGroupIdentifiers() = withAccessScreen { screen, scenario ->
        scenario.onActivity { activity ->
            for (source in listOf(SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.SMS)) {
                val operation = SearchAccessOperation(SearchAccessRequest(source, AccessPurpose.Search), AccessStage.Prompt(settingsRequired = true))
                val data = requireNotNull(screen.coordinator.dialogData(operation))
                assertTrue(data.settingsHint)
                val label = data.permissionGroup ?: activity.getString(source.title)
                assertTrue(label.isNotBlank())
                assertFalse(label.contains("android.permission-group."))
            }
        }
    }

    @Test
    fun restoringAPermissionRequestPreservesItsInFlightStage() {
        val request = SearchAccessRequest(SearchSource.CONTACTS, AccessPurpose.Search)
        for (stage in listOf(
            AccessStage.Dispatched(AccessAction.Permission, rationaleBeforeRequest = true),
            AccessStage.Dispatched(AccessAction.Permission, rationaleBeforeRequest = false),
            AccessStage.Prompt(settingsRequired = true),
        )) {
            val operation = SearchAccessOperation(request, stage)
            assertEquals(operation, SearchAccessOperation.restore(operation.save()))
        }
    }

    @Test
    fun recreatingAfterTapLaunchesOnceWithoutWaitingForTheAnimation() = withAccessScreen { screen, scenario ->
        screen.request(scenario)
        chooseFolder().assertExists()
        compose.mainClock.autoAdvance = false
        chooseFolder().performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(screen.launches.isEmpty())

        scenario.recreate()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, screen.launches.size)
        chooseFolder().assertDoesNotExist()
        screen.returnResult(scenario, uri = null)
        assertTrue(
            screen.preferences.state.value.folders
                .isEmpty(),
        )
        screen.request(scenario)
        chooseFolder().assertExists()
    }

    @Test
    fun recreatingAfterLaunchWaitsForTheOriginalResultAndHandlesCancellation() = withAccessScreen { screen, scenario ->
        screen.request(scenario)
        chooseFolder().performClick()
        compose.waitForIdle()
        assertEquals(1, screen.launches.size)

        scenario.recreate()
        compose.waitForIdle()
        assertEquals(1, screen.launches.size)
        chooseFolder().assertDoesNotExist()
        screen.request(scenario)
        chooseFolder().assertDoesNotExist()
        screen.returnResult(scenario, uri = null)
        assertTrue(
            screen.preferences.state.value.folders
                .isEmpty(),
        )
        screen.request(scenario)
        chooseFolder().assertExists()
    }

    @Test
    fun recreatingWhileTheFolderIsSavingFinishesTheOriginalSelectionOnce() = withAccessScreen { screen, scenario ->
        screen.request(scenario)
        chooseFolder().performClick()
        compose.waitForIdle()
        screen.returnResult(scenario, SELECTED_FOLDER)
        compose.waitUntil(5000) { screen.store.beforeWrite.isCompleted }
        val selection = runBlocking { screen.store.beforeWrite.await() }
        assertEquals(FolderSelectionState.Saving(selection.id), screen.folders.selection.value)
        assertTrue(
            screen.preferences.state.value.folders
                .isEmpty(),
        )

        scenario.recreate()
        screen.request(scenario)
        screen.returnResult(scenario, Uri.parse("content://test/tree/duplicate"))
        chooseFolder().assertDoesNotExist()
        assertEquals(1, screen.launches.size)
        screen.store.allowWrite.complete(Unit)
        compose.waitUntil(5000) { screen.folders.selection.value == null }

        assertEquals(listOf(SELECTED_FOLDER.toString()), screen.preferences.state.value.folders)
        assertEquals(FileAccessMode.FOLDERS, screen.preferences.state.value.fileAccessMode)
        assertTrue(SearchSource.FILES in screen.preferences.state.value.enabled)
        assertEquals(1, screen.store.writes.value)
        assertEquals(1, screen.launches.size)
    }

    private fun chooseFolder() = compose.onNodeWithText(
        InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.search_access_choose_folder),
    )

    private fun withAccessScreen(test: (AccessScreen, ActivityScenario<ComponentActivity>) -> Unit) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        lateinit var device: AndroidDeviceDataRepository
        ActivityScenario.launch(SearchWindowActivity::class.java).use { scenario ->
            scenario.onActivity {
                device = it.device
            }
        }
        val screen = AccessScreen(device)
        app.registerActivityLifecycleCallbacks(screen)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario -> test(screen, scenario) }
        } finally {
            compose.mainClock.autoAdvance = true
            app.unregisterActivityLifecycleCallbacks(screen)
            screen.scope.cancel()
        }
    }

    private class AccessScreen(
        private val device: AndroidDeviceDataRepository,
    ) : Application.ActivityLifecycleCallbacks {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val preferences = AccessPreferences()
        val store = PausedFolderStore(preferences)
        val folders = IndexedFolders(
            preferences,
            object : FolderPermissions {
                override fun retain(folder: String) = true

                override fun readableFolders() = emptySet<String>()

                override fun release(folder: String) = Unit
            },
            store,
            scope,
            Dispatchers.IO,
        )
        val launches = mutableListOf<Int>()
        lateinit var coordinator: SearchAccessCoordinator
            private set
        private lateinit var registry: ActivityResultRegistry

        fun request(scenario: ActivityScenario<ComponentActivity>) {
            scenario.onActivity {
                coordinator.request(SearchAccessRequest(SearchSource.FILES, AccessPurpose.RecoverResult))
            }
        }

        fun returnResult(
            scenario: ActivityScenario<ComponentActivity>,
            uri: Uri?,
        ) {
            scenario.onActivity {
                registry.dispatchResult(
                    launches.single(),
                    if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK,
                    uri?.let { Intent().setData(it) },
                )
            }
        }

        override fun onActivityPostCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) {
            if (activity.javaClass != ComponentActivity::class.java) return
            val host = activity as ComponentActivity
            registry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, contract.createIntent(host, input).action)
                    launches.add(requestCode)
                }
            }.apply {
                onRestoreInstanceState(savedInstanceState?.getBundle("picker"))
            }
            coordinator = SearchAccessCoordinator(host, preferences, device, folders, registry)
            host.setContent {
                MaterialTheme { SearchAccessDialogHost(coordinator) }
            }
        }

        override fun onActivityPostSaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) {
            if (activity.javaClass == ComponentActivity::class.java) {
                val state = Bundle().also(registry::onSaveInstanceState)
                outState.putBundle("picker", state)
            }
        }

        override fun onActivityCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) = Unit

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private class AccessPreferences : PreferencesRepository {
        override val state = MutableStateFlow(
            SearchPreferences().let {
                it.copy(enabled = it.enabled - SearchSource.FILES, fileAccessMode = FileAccessMode.SHARED_STORAGE)
            },
        )
        override val activity = MutableStateFlow(SearchActivityHistory())

        override fun update(transform: (SearchPreferences) -> SearchPreferences) {
            state.value = transform(state.value)
        }

        override fun clearHistory() = Unit

        override fun clearLaunchStatistics() = Unit

        override fun record(
            id: String,
            title: String,
            source: SearchSource,
            query: String,
        ) = Unit
    }

    private class PausedFolderStore(private val preferences: PreferencesRepository) : FolderSelectionStore {
        @Volatile private var pending: FolderSelection? = null
        val beforeWrite = CompletableDeferred<FolderSelection>()
        val allowWrite = CompletableDeferred<Unit>()
        val writes = MutableStateFlow(0)

        override fun pendingFolderSelection(): FolderSelection? = pending

        override suspend fun recordFolderSelection(selection: FolderSelection) {
            pending = selection
        }

        override suspend fun finishFolderSelection(transform: (SearchPreferences) -> SearchPreferences) {
            beforeWrite.complete(requireNotNull(pending))
            allowWrite.await()
            preferences.update(transform)
            writes.value++
            pending = null
        }
    }

    private companion object {
        val SELECTED_FOLDER: Uri = Uri.parse("content://test/tree/original")
    }
}
