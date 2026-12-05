package com.simad.global_search.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object AppIcons {
    private val cache = LruCache<String, Bitmap>(80)
    private val changes = MutableStateFlow(0)
    val generation = changes.asStateFlow()

    @Synchronized
    fun invalidate(packageName: String? = null) {
        if (packageName == null) {
            cache.evictAll()
        } else {
            cache
                .snapshot()
                .keys
                .filter {
                    it.substringBefore(
                        '/',
                    ) == packageName
                }.forEach(cache::remove)
        }
        changes.value++
    }

    fun cached(component: ComponentName): Bitmap? = cache.get(component.flattenToString())

    @Synchronized
    fun restore(
        component: ComponentName,
        icon: Bitmap,
        generation: Int,
    ) {
        if (generation == changes.value) cache.put(component.flattenToString(), icon)
    }

    fun load(
        context: Context,
        component: ComponentName,
    ): Bitmap? {
        val key = component.flattenToString()
        val generationAtStart = changes.value
        return cache.get(key)
            ?: try {
                val manager = context.packageManager
                val info = manager.getActivityInfo(component, 0)
                val drawable = info.loadIcon(manager)
                render(drawable).also { icon ->
                    restore(component, icon, generationAtStart)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: SecurityException) {
                null
            }
    }

    private fun render(drawable: Drawable): Bitmap {
        val size = 192
        val bitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(
            0,
            0,
            size,
            size,
        )
        if (drawable is AdaptiveIconDrawable) {
            drawable.background?.draw(canvas)
            drawable.foreground?.draw(canvas)
        } else {
            drawable.draw(canvas)
        }
        return bitmap
    }
}
