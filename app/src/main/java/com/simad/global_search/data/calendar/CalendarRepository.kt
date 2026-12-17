package com.simad.global_search.data.calendar

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.calendar.CalendarTimes
import com.simad.global_search.data.calendar.DeviceCalendar
import com.simad.global_search.data.calendar.IndexedEvent
import com.simad.global_search.data.calendar.observeCalendar
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.calendarIndex
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PreferencesRepository,
        private val timeSource: Clock,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val firstDraw: InitialDraw,
    ) {
        private val dataSource = CalendarDataSource(context)
        private val mutex = Mutex()
        private val _index = MutableStateFlow(CalendarIndexSnapshot())
        internal val index = _index.asStateFlow()
        private val _clock = MutableStateFlow(timeSource.millis())
        val clock = _clock.asStateFlow()
        private val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                if (!active) return
                scope.launch(ioDispatcher) {
                    _clock.value = timeSource.millis()
                    refresh(force = true)
                }
            }
        }

        @Volatile private var active = false
        private var lastRefresh = 0L
        private var observing = false
        private var refreshJob: Job? = null
        private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!active) return
                refreshJob?.cancel()
                refreshJob = scope.launch(ioDispatcher) {
                    delay(250)
                    refresh(force = true)
                }
            }
        }

        init {
            scope.launch(ioDispatcher) {
                firstDraw.await()
                ContextCompat.registerReceiver(
                    context,
                    timeReceiver,
                    IntentFilter().apply {
                        addAction(Intent.ACTION_TIME_CHANGED)
                        addAction(Intent.ACTION_TIMEZONE_CHANGED)
                        addAction(Intent.ACTION_DATE_CHANGED)
                    },
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                observeCalendar(
                    active = _index.subscriptionCount.map { it > 0 }.onEach { active = it },
                    changes = preferences.state
                        .map { it.calendarIndex }
                        .distinctUntilChanged()
                        .onEach { updateScope() },
                    refresh = { refresh(force = true) },
                    tick = { _clock.value = timeSource.millis() },
                    stop = {
                        refreshJob?.cancelAndJoin()
                        mutex.withLock {
                            if (observing) {
                                context.contentResolver.unregisterContentObserver(observer)
                                observing = false
                            }
                        }
                    },
                )
            }
        }

        fun hasPermission() = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) ==
            PackageManager.PERMISSION_GRANTED

        suspend fun refresh(force: Boolean = false): Unit = withContext(ioDispatcher) {
            val snapshot = updateScope()
            firstDraw.await()
            mutex.withLock {
                if (!isCurrent(snapshot)) return@withLock
                val prefs = requireNotNull(snapshot.options)
                if (!snapshot.granted || !prefs.enabled) {
                    if (observing) {
                        context.contentResolver.unregisterContentObserver(observer)
                        observing = false
                    }
                    return@withLock
                }
                if (!force && _index.value.ready && timeSource.millis() - lastRefresh < 30_000) return@withLock
                try {
                    if (!observing) {
                        context.contentResolver.registerContentObserver(
                            CalendarContract.CONTENT_URI,
                            true,
                            observer,
                        )
                        observing = true
                    }
                    val calendars = dataSource.readCalendars()
                    val selected = calendars
                        .filter { prefs.calendarIds == null || it.id in prefs.calendarIds }
                        .associateBy { it.id }
                    val now = timeSource.millis()
                    val zone = ZoneId.systemDefault()
                    val end = Instant
                        .ofEpochMilli(now)
                        .atZone(zone)
                        .toLocalDate()
                        .plusDays(prefs.calendarDays.toLong())
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli()
                    val agendaTime = if (active) minOf(now, clock.value) else now
                    val start = prefs.agendaStart(agendaTime)
                    val results = if (selected.isEmpty()) {
                        emptyList()
                    } else {
                        dataSource.readEvents(
                            from = start - 86_400_000L,
                            to = end + 86_400_000L,
                            selected = selected,
                        ) { details ->
                            CalendarTimes.overlaps(
                                event = details,
                                start = start,
                                end = end,
                                zone = zone,
                                includeEndAtStart = prefs.pastMinutes > 0,
                            )
                        }
                    }
                    finish(snapshot, calendars, selected, batch(results))
                    lastRefresh = now
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    finish(snapshot, emptyList(), emptyMap(), CalendarEventBatch(issue = IndexIssue.Unavailable))
                }
            }
        }

        private fun updateScope(): CalendarIndexSnapshot = synchronized(_index) {
            val current = _index.value
            val next = current.withScope(preferences.state.value.calendarIndex, granted = hasPermission())
            _index.value = next
            next
        }

        private fun isCurrent(snapshot: CalendarIndexSnapshot): Boolean = _index.value.generation == snapshot.generation && preferences.state.value.calendarIndex == snapshot.options &&
            hasPermission() == snapshot.granted

        private fun finish(
            snapshot: CalendarIndexSnapshot,
            calendars: List<DeviceCalendar>,
            selected: Map<Long, DeviceCalendar>,
            batch: CalendarEventBatch,
        ) {
            synchronized(_index) {
                if (isCurrent(snapshot)) {
                    _index.value = _index.value.copy(
                        calendars = calendars,
                        selected = selected,
                        upcoming = batch,
                        ready = true,
                        revision = _index.value.revision + 1,
                    )
                } else {
                    updateScope()
                }
            }
        }

        internal suspend fun eventsBetween(
            snapshot: CalendarIndexSnapshot,
            first: LocalDate,
            last: LocalDate,
            zone: ZoneId,
            dateMatches: (CalendarResultDetails) -> Boolean = { true },
        ): CalendarEventBatch? = withContext(ioDispatcher) {
            if (!isCurrent(snapshot) || !index.value.acceptsRangeFrom(snapshot)) {
                updateScope()
                return@withContext null
            }
            if (snapshot.selected.isEmpty() || last < first) return@withContext CalendarEventBatch(issue = snapshot.upcoming.issue)
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = last
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            val events = try {
                batch(
                    dataSource.readEvents(from = start - 86_400_000L, to = end + 86_400_000L, selected = snapshot.selected) {
                        CalendarTimes.overlaps(event = it, start = start, end = end, zone = zone) && dateMatches(it)
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                CalendarEventBatch(issue = IndexIssue.Unavailable)
            }
            if (isCurrent(snapshot) && index.value.acceptsRangeFrom(snapshot)) {
                events
            } else {
                updateScope()
                null
            }
        }

        private fun batch(events: List<IndexedEvent>) = CalendarEventBatch(
            events = events.distinctBy { it.id },
            issue = IndexIssue.Limited.takeIf { events.size >= 1000 },
        )
    }
