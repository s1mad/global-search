package com.simad.global_search.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

fun browserSearchIntent(
    context: Context,
    uri: Uri,
): Intent {
    val selector = Intent.makeMainSelectorActivity(
        Intent.ACTION_MAIN,
        Intent.CATEGORY_APP_BROWSER,
    )
    val manager = context.packageManager
    val packages = manager
        .queryIntentActivities(
            selector,
            0,
        ).map { it.activityInfo.packageName }
        .distinct()
    if (packages.isEmpty()) throw ActivityNotFoundException("No browser installed")
    val defaultPackage = manager
        .resolveActivity(
            selector,
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo
        ?.packageName
    if (defaultPackage in packages) {
        return Intent(
            Intent.ACTION_VIEW,
            uri,
        ).setPackage(defaultPackage)
    }
    val intents = packages.map {
        Intent(
            Intent.ACTION_VIEW,
            uri,
        ).setPackage(it)
    }
    return if (intents.size == 1) {
        intents.first()
    } else {
        Intent
            .createChooser(
                intents.first(),
                null,
            ).putExtra(
                Intent.EXTRA_INITIAL_INTENTS,
                intents.drop(1).toTypedArray(),
            )
    }
}

internal data class SearchBrowser(
    val component: ComponentName,
    val label: String,
)

internal fun browsersFor(
    context: Context,
    uri: Uri,
): List<SearchBrowser> {
    val manager = context.packageManager
    val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
    val webIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    val candidates = manager.queryIntentActivities(selector, 0) +
        manager
            .queryIntentActivities(
                webIntent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY or android.content.pm.PackageManager.GET_RESOLVED_FILTER,
            ).filter { it.filter?.countDataAuthorities() == 0 }
    return candidates
        .distinctBy { it.activityInfo.packageName }
        .mapNotNull { browser ->
            val packageName = browser.activityInfo.packageName
            val intent = Intent(webIntent).setPackage(packageName)
            if (manager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY) == null) {
                null
            } else {
                SearchBrowser(
                    component = ComponentName(packageName, browser.activityInfo.name),
                    label = browser.activityInfo.applicationInfo
                        .loadLabel(manager)
                        .toString(),
                )
            }
        }.sortedBy { it.label }
}
