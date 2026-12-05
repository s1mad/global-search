package com.simad.global_search.data.apps

import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.platform.StartupAppIcons
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        firstDraw: InitialDraw,
    ) {
        private val mutex = Mutex()
        private val catalogReady = CompletableDeferred<Unit>()
        private val startupIcons = StartupAppIcons(context, scope, firstDraw, ioDispatcher)
        private val _index = MutableStateFlow(AppIndexSnapshot())
        internal val index = _index.asStateFlow()
        internal val apps = index.map { it.entries }.distinctUntilChanged()
        private val cache = AppsCache(context.cacheDir)

        init {
            scope.launch(ioDispatcher) {
                var entries = emptyList<AppEntry>()
                var issue: IndexIssue? = null
                try {
                    entries = cache.read() ?: launchableApps(context.packageManager)
                        .map { info ->
                            AppEntry(
                                component = ComponentName(
                                    info.activityInfo.packageName,
                                    info.activityInfo.name,
                                ),
                                label = info.loadLabel(context.packageManager).toString(),
                                localeLabels = emptyMap(),
                            )
                        }.distinctBy { it.component }
                } catch (_: SecurityException) {
                    issue = IndexIssue.Unavailable
                } finally {
                    _index.value = AppIndexSnapshot(entries = entries, loading = false, issue = issue)
                    catalogReady.complete(Unit)
                }
                firstDraw.await()
                observePackages()
                refresh()
            }
        }

        private fun observePackages() {
            val packageFilter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context?,
                    intent: Intent?,
                ) {
                    val packageName = intent?.data?.schemeSpecificPart
                    scope.launch(ioDispatcher) {
                        AppIcons.invalidate(packageName)
                        refresh()
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(
                    receiver,
                    packageFilter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                context.registerReceiver(
                    receiver,
                    packageFilter,
                )
            }
            val localeReceiver = object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context?,
                    intent: Intent?,
                ) {
                    scope.launch(ioDispatcher) {
                        AppIcons.invalidate()
                        refresh()
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(
                    localeReceiver,
                    IntentFilter(Intent.ACTION_LOCALE_CHANGED),
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                context.registerReceiver(
                    localeReceiver,
                    IntentFilter(Intent.ACTION_LOCALE_CHANGED),
                )
            }
        }

        suspend fun awaitInitialCatalog() = catalogReady.await()

        internal suspend fun prepareStartupIcons(components: List<ComponentName>) = withContext(ioDispatcher) {
            startupIcons.prepare(components)
        }

        internal suspend fun prepareSearchIcons(components: List<ComponentName>) = withContext(ioDispatcher) {
            for (component in components) {
                ensureActive()
                AppIcons.load(context, component)
            }
        }

        private fun launchableApps(manager: PackageManager) = manager
            .queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0,
            ).filter { it.activityInfo.packageName != context.packageName }

        private suspend fun refresh(): Unit = withContext(ioDispatcher) {
            catalogReady.await()
            mutex.withLock {
                try {
                    val manager = context.packageManager
                    val launchables = launchableApps(manager)
                    val locales = context.resources.configuration.locales
                    val systemTags = (0 until locales.size()).map {
                        locales[it].toLanguageTag()
                    }
                    val localeTags = (SearchLanguage.explicitTags + systemTags).toList()
                    val entries = launchables
                        .map { info ->
                            currentCoroutineContext().ensureActive()
                            val activity = info.activityInfo
                            val localized = localeTags
                                .mapNotNull { tag ->
                                    try {
                                        val packageContext = context.createPackageContext(
                                            activity.packageName,
                                            0,
                                        )
                                        val config = Configuration(
                                            packageContext.resources.configuration,
                                        ).apply {
                                            setLocale(Locale.forLanguageTag(tag))
                                        }
                                        val resources = packageContext
                                            .createConfigurationContext(
                                                config,
                                            ).resources
                                        val resId = activity.labelRes.takeIf { it != 0 }
                                            ?: activity.applicationInfo.labelRes
                                        if (resId == 0) {
                                            null
                                        } else {
                                            tag to resources.getString(resId)
                                        }
                                    } catch (_: PackageManager.NameNotFoundException) {
                                        null
                                    } catch (
                                        _: Resources.NotFoundException,
                                    ) {
                                        null
                                    } catch (_: SecurityException) {
                                        null
                                    }
                                }.toMap()
                            AppEntry(
                                component = ComponentName(
                                    activity.packageName,
                                    activity.name,
                                ),
                                label = info.loadLabel(manager).toString(),
                                localeLabels = localized,
                            )
                        }.distinctBy { it.component }
                        .sortedBy { it.label.lowercase(Locale.ROOT) }
                    _index.value = AppIndexSnapshot(entries = entries, loading = false)
                    cache.write(entries)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _index.value = _index.value.copy(issue = IndexIssue.Unavailable)
                }
            }
        }
    }

internal data class AppIndexSnapshot(
    val entries: List<AppEntry> = emptyList(),
    val loading: Boolean = true,
    val issue: IndexIssue? = null,
)
