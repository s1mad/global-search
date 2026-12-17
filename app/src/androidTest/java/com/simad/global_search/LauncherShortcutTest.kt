package com.simad.global_search

import android.app.SearchManager
import android.content.ComponentName
import android.content.pm.ShortcutManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LauncherShortcutTest {
    @Test
    fun searchShortcutTargetsTheInstalledVariant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val shortcuts = checkNotNull(context.getSystemService(ShortcutManager::class.java))
        val intent = checkNotNull(shortcuts.manifestShortcuts.single { it.id == "search" }.intent)
        assertEquals(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, intent.action)
        assertEquals(ComponentName(context, SearchActivity::class.java), intent.component)
    }

    @Test
    fun sharedFilesAuthorityTargetsTheInstalledVariant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val authority = "${context.packageName}.shared-files"
        val provider = context.packageManager.resolveContentProvider(authority, 0)
        assertNotNull(provider)
        assertEquals(context.packageName, provider?.packageName)
    }
}
