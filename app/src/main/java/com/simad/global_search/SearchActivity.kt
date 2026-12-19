package com.simad.global_search

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.window.SplashScreen

internal const val EXTRA_SEARCH_VISIBLE = "searchVisible"

class SearchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fromLauncher = intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        val query = intent.getStringExtra(SearchManager.QUERY)
        val searchWindow = SearchWindowActivity::class.java.name
        val searchTask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            getSystemService(ActivityManager::class.java).appTasks.firstNotNullOfOrNull { task ->
                task.taskInfo?.takeIf { it.baseActivity?.className == searchWindow }
            }
        } else {
            null
        }
        val searchVisible = Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2 || searchTask?.isVisible == true
        val replaceTask = !searchVisible && searchTask?.topActivity?.className == searchWindow &&
            intent.action != SearchManager.INTENT_ACTION_SEARCH_SETTINGS
        val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && launched) {
            ActivityOptions.makeBasic().setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR).toBundle()
        } else {
            null
        }
        launched = true
        startActivity(
            Intent(this, SearchWindowActivity::class.java).apply {
                action = if (fromLauncher) SearchManager.INTENT_ACTION_GLOBAL_SEARCH else intent.action
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (replaceTask) addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(EXTRA_SEARCH_VISIBLE, searchVisible)
                putExtra(SearchManager.QUERY, query)
                putExtra(SearchManager.EXTRA_SELECT_QUERY, intent.getBooleanExtra(SearchManager.EXTRA_SELECT_QUERY, false))
            },
            options,
        )
        finish()
    }

    private companion object {
        var launched = false
    }
}
