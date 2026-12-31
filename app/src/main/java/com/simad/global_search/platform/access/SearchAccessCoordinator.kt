package com.simad.global_search.platform.access

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.files.FolderAccessError
import com.simad.global_search.data.files.FolderSelectionState
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.data.preferences.FolderSelection
import com.simad.global_search.data.preferences.FolderSelectionEffect
import com.simad.global_search.data.preferences.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class SearchAccessCoordinator(
    private val activity: ComponentActivity,
    private val preferences: PreferencesRepository,
    private val device: AndroidDeviceDataRepository,
    private val folders: IndexedFolders,
    registry: ActivityResultRegistry = activity.activityResultRegistry,
) {
    private val packageUri = Uri.fromParts("package", activity.packageName, null)
    private val operation = MutableStateFlow(
        SearchAccessOperation.restore(activity.savedStateRegistry.consumeRestoredStateForKey(SAVED_STATE)),
    )
    val operations = operation.asStateFlow()
    private var launching: SearchAccessOperation? = null

    private val permissions = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions(), registry) { result ->
        val flow = takeResult(AccessAction.Permission) ?: return@registerForActivityResult
        val permission = requireNotNull(flow.request.source.runtimePermission)
        if (qualifies(flow.request)) {
            complete(flow.request)
        } else {
            val fallback = permissionFallback(
                denied = result[permission] == false,
                rationaleBeforeRequest = (flow.stage as AccessStage.Dispatched).rationaleBeforeRequest,
                rationaleAfterRequest = ActivityCompat.shouldShowRequestPermissionRationale(activity, permission),
            )
            if (fallback != null) operation.value = SearchAccessOperation(flow.request, fallback)
            refresh()
        }
    }

    private val settings = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult(), registry) {
        val flow = takeResult(AccessAction.AppSettings, AccessAction.SharedSettings, AccessAction.Management)
            ?: return@registerForActivityResult
        val action = (flow.stage as AccessStage.Dispatched).action
        val shared = action == AccessAction.SharedSettings
        when {
            action == AccessAction.Management -> refresh()
            qualifies(flow.request, shared = shared) -> complete(flow.request, shared = shared)
            else -> refresh()
        }
    }

    private val folderPicker = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree(), registry) { uri ->
        val flow = takeResult(AccessAction.Folder) ?: return@registerForActivityResult
        if (uri != null) {
            operation.value = flow.copy(stage = AccessStage.SavingFolder)
            if (!folders.selectFolder(FolderSelection(flow.id, uri.toString(), flow.request.purpose.folderEffect))) {
                operation.value = null
            }
        }
    }

    init {
        activity.savedStateRegistry.registerSavedStateProvider(SAVED_STATE) { operation.value?.save() ?: Bundle() }
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                refresh()
                dispatchAccepted()
            }
        })
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                folders.selection.collect(::onFolderSelectionChanged)
            }
        }
    }

    fun request(request: SearchAccessRequest) {
        if (operation.value != null || folders.selection.value != null) return
        val stage = if (request.purpose == AccessPurpose.AddFolder && request.initialFolder != null) {
            AccessStage.Accepted(AccessAction.Folder, waitingForAnimation = false)
        } else {
            initialAccessStage(request.purpose, granted = qualifies(request))
        }
        if (stage == null) {
            complete(request)
            return
        }
        operation.value = SearchAccessOperation(request, stage)
        dispatchAccepted()
    }

    private fun refresh() {
        activity.lifecycleScope.launch { device.refreshAccess() }
    }

    fun dialogData(flow: SearchAccessOperation): AccessDialogData? {
        val prompt = when (flow.stage) {
            is AccessStage.Prompt -> flow.stage
            is AccessStage.Accepted -> if (flow.stage.waitingForAnimation) flow.stage.prompt else return null
            else -> return null
        }
        val hasNoMessage = prompt.message == null
        val needsFileAccess = flow.request.source == SearchSource.FILES
        val offersFolderPicker = prompt.message == R.string.search_access_folder_unavailable ||
            (hasNoMessage && needsFileAccess && flow.request.purpose != AccessPurpose.SharedStorage)
        return accessDialogData(
            request = flow.request,
            message = prompt.message,
            settingsRequired = prompt.settingsRequired,
            folderAvailable = offersFolderPicker && Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).canLaunch(),
            sharedAvailable = hasNoMessage && needsFileAccess &&
                flow.request.purpose !in setOf(AccessPurpose.AddFolder, AccessPurpose.SelectedFolders) && SharedStorageAccess.canRequest(activity),
            appSettingsAvailable = hasNoMessage && !needsFileAccess && prompt.settingsRequired && appSettingsIntent().canLaunch(),
            permissionGroup = if (prompt.settingsRequired && hasNoMessage) systemPermissionGroupLabel(flow.request.source) else null,
        )
    }

    fun dismiss(flow: SearchAccessOperation) {
        val current = operation.value
        val accepted = current?.stage as? AccessStage.Accepted
        if (current?.id == flow.id && accepted?.action == AccessAction.Close) operation.value = null
    }

    fun actionFinished(
        flow: SearchAccessOperation,
        action: AccessAction,
    ) {
        val current = operation.value
        val accepted = current?.stage as? AccessStage.Accepted
        if (current?.id == flow.id && accepted?.action == action && accepted.waitingForAnimation) {
            operation.value = current.copy(stage = accepted.copy(waitingForAnimation = false))
            dispatchAccepted()
        }
    }

    private fun qualifies(
        request: SearchAccessRequest,
        shared: Boolean = false,
    ): Boolean = qualifiesAccess(request, device.readPermissions(), preferences.state.value, shared)

    private fun complete(
        request: SearchAccessRequest,
        shared: Boolean = false,
    ) {
        preferences.update { completeAccess(request, it, shared) }
        refresh()
    }

    fun accept(
        flow: SearchAccessOperation,
        action: AccessAction,
    ) {
        val prompt = flow.stage as? AccessStage.Prompt ?: return
        if (operation.value == flow) {
            operation.value = flow.copy(stage = AccessStage.Accepted(action, waitingForAnimation = true, prompt = prompt))
        }
    }

    private fun dispatchAccepted() {
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || launching != null) return
        val flow = operation.value ?: return
        val accepted = flow.stage as? AccessStage.Accepted ?: return
        if (accepted.waitingForAnimation) return
        val launched = when (accepted.action) {
            AccessAction.Permission -> {
                if (qualifies(flow.request)) {
                    operation.value = null
                    complete(flow.request)
                    return
                }
                val permission = requireNotNull(flow.request.source.runtimePermission)
                launch(
                    flow,
                    accepted.action,
                    rationaleBeforeRequest = ActivityCompat.shouldShowRequestPermissionRationale(activity, permission),
                ) { permissions.launch(arrayOf(permission)) }
            }

            AccessAction.Folder -> {
                launch(flow, accepted.action) {
                    folderPicker.launch(
                        flow.request.initialFolder?.let(Uri::parse) ?: DocumentsContract.buildDocumentUri(DOCUMENTS_PROVIDER, "primary:Documents"),
                    )
                }
            }

            AccessAction.SharedSettings -> {
                if (qualifies(flow.request, shared = true)) {
                    operation.value = null
                    complete(flow.request, shared = true)
                    return
                }
                SharedStorageAccess.settingsIntents(activity).any { intent ->
                    launch(flow, accepted.action) { settings.launch(intent) }
                }
            }

            AccessAction.AppSettings, AccessAction.Management -> {
                launch(flow, accepted.action) { settings.launch(appSettingsIntent()) }
            }

            AccessAction.Hide -> {
                preferences.update { hideAccess(flow.request, it) }
                operation.value = null
                return
            }

            AccessAction.Close -> {
                operation.value = null
                return
            }
        }
        if (!launched) operation.value = SearchAccessOperation(flow.request, AccessStage.Prompt(R.string.search_access_system_unavailable))
    }

    private fun launch(
        flow: SearchAccessOperation,
        action: AccessAction,
        rationaleBeforeRequest: Boolean = false,
        send: () -> Unit,
    ): Boolean {
        val dispatched = flow.copy(stage = AccessStage.Dispatched(action, rationaleBeforeRequest))
        launching = dispatched
        try {
            send()
            if (operation.value == flow) operation.value = dispatched
            return true
        } catch (_: ActivityNotFoundException) {
            return false
        } catch (_: SecurityException) {
            return false
        } finally {
            launching = null
        }
    }

    private fun takeResult(vararg actions: AccessAction): SearchAccessOperation? {
        val flow = (launching ?: operation.value) ?: return null
        val dispatched = flow.stage as? AccessStage.Dispatched ?: return null
        if (flow.id != operation.value?.id || dispatched.action !in actions) return null
        operation.value = null
        launching = null
        return flow
    }

    private fun onFolderSelectionChanged(selection: FolderSelectionState?) {
        val flow = operation.value
        if (selection == null) {
            if (flow?.stage == AccessStage.SavingFolder) operation.value = null
            return
        }
        if (flow != null && flow.id != selection.id) return
        when (selection) {
            is FolderSelectionState.Saving -> {
                if (flow != null) operation.value = flow.copy(stage = AccessStage.SavingFolder)
            }

            is FolderSelectionState.Finished -> {
                val message = when (selection.error) {
                    null -> null
                    FolderAccessError.LIMIT_REACHED -> R.string.error_folder_limit
                    FolderAccessError.ACCESS_FAILED -> R.string.search_access_folder_unavailable
                }
                val request = flow?.request ?: SearchAccessRequest(SearchSource.FILES, AccessPurpose.AddFolder)
                operation.value = message?.let { SearchAccessOperation(request, AccessStage.Prompt(it)) }
                folders.acknowledgeSelection(selection.id)
                refresh()
            }
        }
    }

    private val AccessPurpose.folderEffect: FolderSelectionEffect
        get() = when (this) {
            AccessPurpose.AddFolder -> FolderSelectionEffect.AddFolder
            AccessPurpose.SelectedFolders -> FolderSelectionEffect.SelectFolders
            AccessPurpose.FileContents -> FolderSelectionEffect.EnableContents
            else -> FolderSelectionEffect.EnableFiles
        }

    private fun appSettingsIntent() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    private fun Intent.canLaunch(): Boolean = resolveActivity(activity.packageManager) != null

    private fun systemPermissionGroupLabel(source: SearchSource): String? {
        val permission = source.runtimePermission ?: return null
        return try {
            val group = activity.packageManager.getPermissionInfo(permission, 0).group ?: return null
            permissionGroupLabel(
                group,
                activity.packageManager
                    .getPermissionGroupInfo(group, 0)
                    .loadLabel(activity.packageManager)
                    .toString(),
            )
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private val SearchSource.runtimePermission: String?
        get() = when (this) {
            SearchSource.CALENDAR -> Manifest.permission.READ_CALENDAR
            SearchSource.CONTACTS -> Manifest.permission.READ_CONTACTS
            SearchSource.SMS -> Manifest.permission.READ_SMS
            else -> null
        }

    private companion object {
        const val SAVED_STATE = "searchAccess"
        const val DOCUMENTS_PROVIDER = "com.android.externalstorage.documents"
    }
}
