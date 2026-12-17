package com.simad.global_search.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings

internal fun Context.openAppInfo(packageName: String): Boolean = try {
    startExternalActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts(
                "package",
                packageName,
                null,
            ),
        ),
    )
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

internal fun requestAppShortcut(
    context: Context,
    component: ComponentName,
    title: String,
): Boolean {
    return try {
        val manager = context.getSystemService(ShortcutManager::class.java)
        if (!manager.isRequestPinShortcutSupported) return false
        val shortcut = ShortcutInfo
            .Builder(
                context,
                "app:${component.flattenToString()}",
            ).setShortLabel(title)
            .setLongLabel(title)
            .setIntent(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(component)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                    ),
            )
        AppIcons
            .load(
                context = context,
                component = component,
            )?.let { shortcut.setIcon(Icon.createWithBitmap(it)) }
        manager.requestPinShortcut(
            shortcut.build(),
            null,
        )
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
