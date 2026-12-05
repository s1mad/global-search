package com.simad.global_search

import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlobalSearchContractTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val component = ComponentName(
        context,
        SearchActivity::class.java,
    )

    @Test
    fun providerIsVisibleToDefaultOnlyResolver() {
        val matches = context.packageManager.queryIntentActivities(
            Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        assertTrue(
            matches.any {
                ComponentName(
                    it.activityInfo.packageName,
                    it.activityInfo.name,
                ) == component
            },
        )
        val info = context.packageManager.getActivityInfo(
            component,
            0,
        )
        assertTrue(info.exported)
    }

    @Test
    fun standardSearchHasParsedSearchableMetadata() {
        val manager = context.getSystemService(SearchManager::class.java)
        val searchable = manager.getSearchableInfo(component)
        assertNotNull(searchable)
        assertEquals(
            component,
            searchable.searchActivity,
        )
        assertTrue(manager.searchablesInGlobalSearch.any { it.searchActivity == component })
    }

    @Test
    fun standaloneLauncherResolvesWithoutPrivileges() {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        assertNotNull(launch)
        val permissions = context.packageManager
            .getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            ).requestedPermissions
            .orEmpty()
            .toSet()
        assertTrue("android.permission.INTERNET" in permissions)
        assertFalse("android.permission.GLOBAL_SEARCH" in permissions)
        assertFalse("android.permission.QUERY_ALL_PACKAGES" in permissions)
    }
}
