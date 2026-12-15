package com.simad.global_search.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.startup.InitialDraw
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

private const val MAX_ICON_BYTES = 256 * 1024
private const val STARTUP_ICON_WORKERS = 3
private const val STARTUP_ICON_SAVE_DELAY_MS = 250L

internal class StartupAppIcons(
    private val context: Context,
    private val scope: CoroutineScope,
    private val firstDraw: InitialDraw,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val file = AtomicFile(File(context.cacheDir, "startup-icons-v1"))
    private val mutex = Mutex()
    private val iconDispatcher = ioDispatcher.limitedParallelism(STARTUP_ICON_WORKERS)
    private var initialized = false
    private var saved = emptyList<ComponentName>()
    private var savedGeneration = 0
    private var write: Job? = null

    suspend fun prepare(components: List<ComponentName>) = mutex.withLock {
        if (components.isEmpty()) {
            write?.cancel()
            return@withLock
        }
        val generation = AppIcons.generation.value
        if (!initialized) {
            saved = restore(components.toSet(), generation)
            savedGeneration = generation
            initialized = true
        }
        val missing = components.filter { AppIcons.cached(it) == null }
        if (missing.isNotEmpty()) {
            coroutineScope {
                missing.map { component -> async(iconDispatcher) { AppIcons.load(context, component) } }.awaitAll()
            }
        }
        write?.cancel()
        if (components == saved && generation == savedGeneration) {
            return@withLock
        }

        write = scope.launch(ioDispatcher) {
            firstDraw.await()
            delay(STARTUP_ICON_SAVE_DELAY_MS)
            mutex.withLock {
                if (generation == AppIcons.generation.value && save(components, generation)) {
                    saved = components
                    savedGeneration = generation
                }
            }
        }
    }

    private fun restore(
        components: Set<ComponentName>,
        generation: Int,
    ): List<ComponentName> = try {
        DataInputStream(file.openRead().buffered()).use { input ->
            if (input.readUTF() != configurationKey()) return@use emptyList()
            val count = input.readInt()
            if (count !in 1..AppGrid.MAX_RESULTS) return@use emptyList()
            buildList {
                repeat(count) {
                    val component = ComponentName.unflattenFromString(input.readUTF())
                    val version = input.readLong()
                    val size = input.readInt()
                    if (size !in 1..MAX_ICON_BYTES) throw IOException()
                    if (component == null || component !in components) {
                        if (input.skipBytes(size) != size) throw IOException()
                        return@repeat
                    }
                    val pixels = ByteArray(size)
                    input.readFully(pixels)
                    if (packageVersion(component) == version) {
                        val bitmap = BitmapFactory.decodeByteArray(pixels, 0, size)
                        if (bitmap != null) {
                            AppIcons.restore(component, bitmap, generation)
                            add(component)
                        }
                    }
                }
            }
        }
    } catch (_: IOException) {
        emptyList()
    }

    private fun save(
        components: List<ComponentName>,
        generation: Int,
    ): Boolean {
        val output = try {
            file.startWrite()
        } catch (_: IOException) {
            return false
        }
        return try {
            val data = DataOutputStream(output)
            data.writeUTF(configurationKey())
            data.writeInt(components.size)
            for (component in components) {
                val bitmap = AppIcons.cached(component) ?: throw IOException()
                val version = packageVersion(component) ?: throw IOException()
                val bytes = ByteArrayOutputStream()
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes) ||
                    bytes.size() !in 1..MAX_ICON_BYTES
                ) {
                    throw IOException()
                }
                data.writeUTF(component.flattenToString())
                data.writeLong(version)
                data.writeInt(bytes.size())
                bytes.writeTo(data)
            }
            if (generation != AppIcons.generation.value) throw IOException()
            file.finishWrite(output)
            true
        } catch (_: IOException) {
            file.failWrite(output)
            false
        }
    }

    private fun configurationKey() = with(context.resources.configuration) {
        "${locales.toLanguageTags()}:$densityDpi:$uiMode"
    }

    private fun packageVersion(component: ComponentName): Long? = try {
        context.packageManager.getPackageInfo(component.packageName, 0).lastUpdateTime
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
