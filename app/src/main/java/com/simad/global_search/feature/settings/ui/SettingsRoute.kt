package com.simad.global_search.feature.settings.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.R
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsViewModel
import com.simad.global_search.feature.settings.ui.pages.AppAliasesPage
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.components.InfoDialog
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
internal fun SettingsRoute(
    onDismiss: () -> Unit,
    onAccessRequest: (SearchAccessRequest) -> Unit,
    initialDestination: SettingsDestination = SettingsDestination.Page(SettingsSection.MAIN),
    targetSetting: String? = null,
) {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (initialDestination is SettingsDestination.EditAliases) {
        AppAliasesPage(
            destination = initialDestination,
            state = state,
            onEvent = viewModel::onEvent,
            onBack = onDismiss,
        )
        return
    }
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        if (!opened) {
            viewModel.onEvent(SettingsEvent.Opened)
            opened = true
        }
    }
    val context = LocalContext.current
    val exportFilename = stringResource(R.string.settings_export_filename)
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.editor.importComplete) {
        if (state.editor.importComplete) {
            Toast.makeText(context, R.string.settings_imported, Toast.LENGTH_SHORT).show()
            viewModel.onEvent(SettingsEvent.SettingsImportResultShown)
        }
    }
    val exportSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val exported = viewModel.exportSettings(uri)
                val message = if (exported) R.string.settings_exported else R.string.settings_export_failed
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { viewModel.reviewSettingsImport(uri) }
        }
    }

    var requestedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    val importFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { result ->
        requestedFolder?.let { viewModel.completeImportedFolder(it, result?.toString()) }
        requestedFolder = null
    }

    fun chooseFile() {
        importSettings.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    SettingsNavigation(
        state = state,
        onEvent = { event ->
            val request = state.accessRequestFor(event)
            if (request != null) onAccessRequest(request) else viewModel.onEvent(event)
        },
        onSystemAction = { action ->
            when (action) {
                is SettingsSystemAction.Access -> {
                    onAccessRequest(action.request)
                }

                SettingsSystemAction.Export -> {
                    exportSettings.launch(exportFilename)
                }

                is SettingsSystemAction.GrantImportedSource -> {
                    viewModel.requestImportedAccess(action.item)
                    onAccessRequest(action.item.request)
                }

                is SettingsSystemAction.SelectImportFolder -> {
                    if (requestedFolder == null) {
                        requestedFolder = action.uri
                        try {
                            val tree = Uri.parse(action.uri)
                            importFolder.launch(DocumentsContract.buildDocumentUri(tree.authority, DocumentsContract.getTreeDocumentId(tree)))
                        } catch (_: ActivityNotFoundException) {
                            requestedFolder = null
                            viewModel.completeImportedFolder(action.uri, null)
                            Toast.makeText(context, R.string.import_picker_missing, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                SettingsSystemAction.Import -> {
                    chooseFile()
                }
            }
        },
        onDismiss = onDismiss,
        initialDestination = initialDestination,
        targetSetting = targetSetting,
    )
    state.editor.pendingImport?.let { imported ->
        val message = when (imported) {
            is SettingsImport.Ready -> return@let
            SettingsImport.Unavailable -> R.string.settings_import_unavailable
            SettingsImport.Invalid -> R.string.settings_import_invalid
            SettingsImport.UnsupportedSchema -> R.string.settings_import_unsupported
        }
        InfoDialog(
            title = stringResource(R.string.import_settings),
            text = stringResource(message),
            dismiss = { viewModel.onEvent(SettingsEvent.DismissSettingsImport) },
            confirmLabel = stringResource(R.string.settings_import_choose_file),
            confirm = ::chooseFile,
        )
    }
}
