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
    val packages = context.packageManager
        .queryIntentActivities(
            selector,
            0,
        ).map { it.activityInfo.packageName }
        .distinct()
    if (packages.isEmpty()) throw ActivityNotFoundException("No browser installed")
    val defaultPackage = context.packageManager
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
        externalActivityChooser(intents)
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
    val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
    val webIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    val candidates = context.packageManager.queryIntentActivities(selector, 0) +
        context.packageManager
            .queryIntentActivities(
                webIntent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY or android.content.pm.PackageManager.GET_RESOLVED_FILTER,
            ).filter { it.filter?.countDataAuthorities() == 0 }
    return candidates
        .distinctBy { it.activityInfo.packageName }
        .mapNotNull { browser ->
            val intent = Intent(webIntent).setPackage(browser.activityInfo.packageName)
            if (context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY) == null) {
                null
            } else {
                SearchBrowser(
                    component = ComponentName(browser.activityInfo.packageName, browser.activityInfo.name),
                    label = browser.activityInfo.applicationInfo
                        .loadLabel(context.packageManager)
                        .toString(),
                )
            }
        }.sortedBy { it.label }
}
