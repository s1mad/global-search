package com.simad.global_search

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import com.simad.global_search.feature.defaultsearch.DefaultSearchAvailability
import com.simad.global_search.feature.defaultsearch.DefaultSearchPage
import com.simad.global_search.feature.defaultsearch.DefaultSearchTarget
import com.simad.global_search.feature.defaultsearch.inspectDefaultSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSearchSystemTest {
    @Test
    fun pixelWithOnlyDefaultAppsHasNoSelectionRoute() {
        val availability = inspectDefaultSearch(
            ownPackage = "example.search",
            resolve = { intent, flags ->
                when (intent.action) {
                    Intent.ACTION_MAIN -> {
                        assertTrue(intent.hasCategory(Intent.CATEGORY_HOME))
                        assertEquals(PackageManager.MATCH_DEFAULT_ONLY, flags)
                        activity("com.google.android.apps.nexuslauncher")
                    }

                    Settings.ACTION_SETTINGS -> {
                        activity("com.android.settings")
                    }

                    Settings.ACTION_SEARCH_SETTINGS -> {
                        null
                    }

                    else -> {
                        error("Unexpected action ${intent.action}")
                    }
                }
            },
            hasPermission = { false },
            selected = { false },
        )
        assertEquals(DefaultSearchAvailability(selected = false, target = null, isXiaomiLauncher = false), availability)
    }

    @Test
    fun systemSearchSettingsAreScopedToTheSettingsPackage() {
        val availability = inspectDefaultSearch(
            ownPackage = "example.search",
            resolve = { intent, flags ->
                when (intent.action) {
                    Intent.ACTION_MAIN -> {
                        activity("example.launcher", system = false)
                    }

                    Settings.ACTION_SETTINGS -> {
                        activity("example.system.settings")
                    }

                    Settings.ACTION_SEARCH_SETTINGS -> {
                        assertEquals("example.system.settings", intent.getPackage())
                        assertEquals(PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY, flags)
                        activity("example.system.settings", "example.system.settings.Search")
                    }

                    else -> {
                        error("Unexpected action ${intent.action}")
                    }
                }
            },
            hasPermission = { false },
            selected = { false },
        )
        assertEquals(
            DefaultSearchTarget(DefaultSearchPage.SearchSettings, "example.system.settings", "example.system.settings.Search"),
            availability.target,
        )
    }

    @Test
    fun xiaomiPreferencesUseTheActiveLauncherAndDoNotReadAndroidsGlobalProvider() {
        for (launcher in listOf("com.miui.home", "com.mi.android.globallauncher")) {
            val availability = inspectXiaomi(launcher, activity(launcher, "$launcher.Preferences"))
            assertTrue(availability.isXiaomiLauncher)
            assertFalse(availability.selected)
            assertEquals(
                DefaultSearchTarget(DefaultSearchPage.XiaomiLauncher, launcher, "$launcher.Preferences"),
                availability.target,
            )
        }
    }

    @Test
    fun xiaomiWithoutAnAccessibleLauncherActivityKeepsTheManualRoute() {
        val launcher = "com.miui.home"
        for (handler in listOf(
            null,
            activity(launcher).apply { exported = false },
            activity(launcher).apply { enabled = false },
            activity(launcher).apply { permission = "example.permission.PRIVATE" },
            activity("another.launcher"),
        )) {
            val availability = inspectXiaomi(launcher, handler)
            assertTrue(availability.isXiaomiLauncher)
            assertFalse(availability.selected)
            assertNull(availability.target)
        }
    }

    @Test
    fun nonSystemImitationOfALauncherHasNoXiaomiRoute() {
        val availability = inspectDefaultSearch(
            ownPackage = "example.search",
            resolve = { intent, _ ->
                when (intent.action) {
                    Intent.ACTION_MAIN -> activity("com.miui.home", system = false)
                    Settings.ACTION_SETTINGS -> null
                    else -> error("Unexpected action ${intent.action}")
                }
            },
            hasPermission = { false },
            selected = { false },
        )
        assertFalse(availability.isXiaomiLauncher)
        assertNull(availability.target)
    }

    private fun inspectXiaomi(
        launcher: String,
        handler: ActivityInfo?,
    ) = inspectDefaultSearch(
        ownPackage = "example.search",
        resolve = { intent, flags ->
            when (intent.action) {
                Intent.ACTION_MAIN -> {
                    assertTrue(intent.hasCategory(Intent.CATEGORY_HOME))
                    assertEquals(PackageManager.MATCH_DEFAULT_ONLY, flags)
                    activity(launcher)
                }

                Intent.ACTION_APPLICATION_PREFERENCES -> {
                    assertEquals(launcher, intent.getPackage())
                    assertEquals(PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY, flags)
                    handler
                }

                else -> {
                    error("Unexpected action ${intent.action}")
                }
            }
        },
        hasPermission = { false },
        selected = { error("Android's search provider does not identify the HyperOS provider") },
    )

    private fun activity(
        pkg: String,
        className: String = "$pkg.Activity",
        system: Boolean = true,
    ) = ActivityInfo().apply {
        packageName = pkg
        name = className
        exported = true
        enabled = true
        applicationInfo = ApplicationInfo().apply {
            enabled = true
            flags = if (system) ApplicationInfo.FLAG_SYSTEM else 0
        }
    }
}
