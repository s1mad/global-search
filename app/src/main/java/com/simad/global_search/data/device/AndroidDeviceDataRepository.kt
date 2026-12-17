package com.simad.global_search.data.device

import com.simad.global_search.data.apps.AppsRepository
import com.simad.global_search.data.calendar.CalendarRepository
import com.simad.global_search.data.contacts.ContactsRepository
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.SourceStatus
import com.simad.global_search.data.files.FilesRepository
import com.simad.global_search.data.files.SharedStorageAccess
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.sms.SmsRepository
import com.simad.global_search.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidDeviceDataRepository
    @Inject
    internal constructor(
        private val apps: AppsRepository,
        private val contacts: ContactsRepository,
        private val calendar: CalendarRepository,
        private val files: FilesRepository,
        private val sms: SmsRepository,
        private val preferences: PreferencesRepository,
        private val history: SearchAccessHistory,
        @ApplicationScope scope: CoroutineScope,
    ) : DeviceDataRepository {
        private val permissions = MutableStateFlow(readPermissions())
        override val state = combine(
            combine(apps.index, contacts.index, ::Pair),
            calendar.index,
            files.index,
            combine(permissions, history.state, ::Pair),
            calendar.clock,
        ) { (appsIndex, contactsIndex), calendarIndex, filesIndex, (access, decisions), now ->
            DeviceData(
                accessDecisions = decisions,
                apps = appsIndex.entries,
                calendars = calendarIndex.calendars,
                permissions = access,
                status = SourceStatus(
                    appsLoading = appsIndex.loading,
                    appsError = appsIndex.issue,
                    contactsError = contactsIndex.issue,
                    contactsIndexed = contactsIndex.indexed,
                    filesError = filesIndex.issue,
                    filesLoading = filesIndex.loading,
                    fileIndexGeneration = filesIndex.generation,
                    calendarError = calendarIndex.upcoming.issue,
                    calendarIndexGeneration = calendarIndex.generation,
                    calendarLoading = !calendarIndex.ready,
                ),
                calendarTime = if (access.calendar && calendarIndex.calendars.isNotEmpty()) now else 0,
            )
        }.stateIn(
            scope,
            SharingStarted.WhileSubscribed(5000),
            DeviceData(permissions = permissions.value, accessDecisions = history.state.value),
        )

        override suspend fun refreshAccess() {
            val current = readPermissions()
            history.observe(current, preferences.state.value)
            permissions.value = current
            sms.refreshAccess(smsGranted = current.sms, contactsGranted = current.contacts)
            supervisorScope {
                launch { contacts.refresh() }
                launch { calendar.refresh() }
                launch { files.refresh() }
            }
        }

        override suspend fun refreshFiles() {
            files.refresh(force = true)
        }

        internal fun readPermissions() = DevicePermissions(
            contacts = contacts.hasPermission(),
            calendar = calendar.hasPermission(),
            sharedStorage = SharedStorageAccess.granted(),
            readableFolders = files.allowedRoots(),
            sms = sms.hasPermission(),
        )
    }
