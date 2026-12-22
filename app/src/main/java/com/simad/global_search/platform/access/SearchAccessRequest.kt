package com.simad.global_search.platform.access

import com.simad.global_search.core.search.SearchSource

internal data class SearchAccessRequest(
    val source: SearchSource,
    val purpose: AccessPurpose,
    val initialFolder: String? = null,
)

internal enum class AccessPurpose {
    Search,
    RecoverResult,
    EnableSource,
    CalendarWidget,
    HomeCalendarWidget,
    FileContents,
    SelectedFolders,
    AddFolder,
    SharedStorage,
    ImportPermission,
    ManagePermission,
    ManageAppPermissions,
}
