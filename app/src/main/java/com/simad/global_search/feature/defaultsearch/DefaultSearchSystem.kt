package com.simad.global_search.feature.defaultsearch

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import com.simad.global_search.SearchActivity
import com.simad.global_search.di.IoDispatcher
import com.simad.global_search.platform.startExternalActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class DefaultSearchSystem
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @IoDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        suspend fun inspect(): DefaultSearchAvailability = withContext(dispatcher) {
            inspectDefaultSearch(
                ownPackage = context.packageName,
                resolve = { intent, flags -> context.packageManager.resolveActivity(intent, flags)?.activityInfo },
                hasPermission = { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED },
                selected = ::selected,
            )
        }

        private fun selected(): Boolean = try {
            context.getSystemService(SearchManager::class.java)?.globalSearchActivity == ComponentName(context, SearchActivity::class.java)
        } catch (_: SecurityException) {
            false
        }
    }

internal fun inspectDefaultSearch(
    ownPackage: String,
    resolve: (Intent, Int) -> ActivityInfo?,
    hasPermission: (String) -> Boolean,
    selected: () -> Boolean,
): DefaultSearchAvailability {
    fun component(
        action: String,
        packageName: String? = null,
    ): ComponentName? {
        val intent = Intent(action).setPackage(packageName)
        val activity = resolve(intent, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY) ?: return null
        return if (
            activity.exported && activity.enabled && activity.applicationInfo.enabled &&
            (activity.permission == null || hasPermission(activity.permission)) &&
            activity.packageName != ownPackage && activity.packageName != "android" &&
            (packageName == null || activity.packageName == packageName)
        ) {
            ComponentName(activity.packageName, activity.name)
        } else {
            null
        }
    }

    val home = resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
    val xiaomiHome = home?.takeIf {
        it.packageName in setOf("com.miui.home", "com.mi.android.globallauncher") &&
            it.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }
    if (xiaomiHome != null) {
        val preferences = component(Intent.ACTION_APPLICATION_PREFERENCES, xiaomiHome.packageName)
        val target = preferences?.let {
            DefaultSearchTarget(DefaultSearchPage.XiaomiLauncher, it.packageName, it.className)
        }
        return DefaultSearchAvailability(selected = false, target = target, isXiaomiLauncher = true)
    }

    if (selected()) return DefaultSearchAvailability(selected = true, target = null, isXiaomiLauncher = false)

    val settingsPackage = component(Settings.ACTION_SETTINGS)?.packageName
    val direct = settingsPackage?.let { component(Settings.ACTION_SEARCH_SETTINGS, it) }
    val target = direct?.let { DefaultSearchTarget(DefaultSearchPage.SearchSettings, it.packageName, it.className) }
    return DefaultSearchAvailability(selected = false, target = target, isXiaomiLauncher = false)
}

internal fun Context.openDefaultSearchSettings(target: DefaultSearchTarget): Boolean {
    val action = when (target.page) {
        DefaultSearchPage.SearchSettings -> Settings.ACTION_SEARCH_SETTINGS
        DefaultSearchPage.XiaomiLauncher -> Intent.ACTION_APPLICATION_PREFERENCES
    }
    return try {
        startExternalActivity(Intent(action).setClassName(target.packageName, target.className))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
