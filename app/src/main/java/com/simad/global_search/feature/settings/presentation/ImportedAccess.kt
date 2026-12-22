package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.canSearch
import com.simad.global_search.data.files.MAX_INDEXED_FOLDERS
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import java.net.URI
import java.net.URISyntaxException

data class ImportedAccess internal constructor(
    internal val items: List<ImportedAccessItem>,
    internal val statuses: Map<ImportedAccessItem, ImportedAccessStatus> = emptyMap(),
)

sealed interface ImportedAccessItem {
    data class Folder(val uri: String) : ImportedAccessItem

    data class Source(val source: SearchSource) : ImportedAccessItem {
        internal val request: SearchAccessRequest
            get() = SearchAccessRequest(source, if (source == SearchSource.FILES) AccessPurpose.SharedStorage else AccessPurpose.ImportPermission)
    }
}

internal enum class ImportedAccessStatus { Granted, NotGranted, WrongFolder }

internal fun SettingsImport.Ready.neededAccess(permissions: DevicePermissions): ImportedAccess? {
    val items = buildList {
        importableFolders.filterNot { it in availableFolders }.forEach { add(ImportedAccessItem.Folder(it)) }
        for (source in listOf(SearchSource.CONTACTS, SearchSource.CALENDAR, SearchSource.SMS)) {
            if (source in settings.enabled && !permissions.canSearch(source, settings)) {
                add(ImportedAccessItem.Source(source))
            }
        }
        if (SearchSource.FILES in settings.enabled && settings.fileAccessMode == FileAccessMode.SHARED_STORAGE && !permissions.sharedStorage) {
            add(ImportedAccessItem.Source(SearchSource.FILES))
        }
    }
    return items.takeIf { it.isNotEmpty() }?.let { ImportedAccess(it) }
}

internal val SettingsImport.Ready.importableFolders: List<String>
    get() = settings.folders
        .distinct()
        .filter { it in availableFolders || isImportFolder(it) }
        .let { folders ->
            val missing = folders.filterNot { it in availableFolders }.take((MAX_INDEXED_FOLDERS - availableFolders.size).coerceAtLeast(0))
            folders.filter { it in availableFolders || it in missing }
        }

internal fun isImportFolder(value: String): Boolean {
    val uri = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return false
    }
    val path = uri.rawPath.orEmpty().split('/')
    return uri.scheme == "content" && !uri.rawAuthority.isNullOrBlank() &&
        path.size == 3 && path[0].isEmpty() && path[1] == "tree" && path[2].isNotBlank() &&
        uri.rawQuery == null && uri.rawFragment == null
}
