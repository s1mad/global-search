package com.simad.global_search.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import androidx.core.content.ContextCompat
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.contacts.IndexedContact
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.index.readProvider
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PreferencesRepository,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        private val indexLimit = 10_000
        private val mutex = Mutex()
        private val _index = MutableStateFlow(ContactIndexSnapshot())
        internal val index = _index.asStateFlow()
        internal val contacts = index.map { it.entries }.distinctUntilChanged()
        private var observing = false
        private var refreshJob: Job? = null
        private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refreshJob?.cancel()
                refreshJob = scope.launch(ioDispatcher) {
                    delay(250)
                    refresh()
                }
            }
        }

        init {
            scope.launch(ioDispatcher) {
                preferences.state
                    .map {
                        SearchSource.CONTACTS in it.enabled
                    }.distinctUntilChanged()
                    .collect { refresh() }
            }
        }

        fun hasPermission() = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) ==
            PackageManager.PERMISSION_GRANTED

        suspend fun refresh(): Unit = withContext(ioDispatcher) {
            mutex.withLock {
                if (!hasPermission() ||
                    SearchSource.CONTACTS !in preferences.state.value.enabled
                ) {
                    _index.value = ContactIndexSnapshot()
                    if (observing) {
                        context.contentResolver.unregisterContentObserver(observer)
                        observing = false
                    }
                    return@withLock
                }
                try {
                    if (!observing) {
                        context.contentResolver.registerContentObserver(
                            ContactsContract.Contacts.CONTENT_URI,
                            true,
                            observer,
                        )
                        observing = true
                    }
                    val results = context.contentResolver
                        .readProvider(
                            Phone.CONTENT_URI,
                            arrayOf(
                                Phone.CONTACT_ID,
                                Phone.DISPLAY_NAME,
                                Phone.NUMBER,
                                Phone.NORMALIZED_NUMBER,
                            ),
                            sortOrder = Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
                        ) { cursor, signal ->
                            val contacts = mutableListOf<IndexedContact>()
                            val idColumn = cursor.getColumnIndexOrThrow(Phone.CONTACT_ID)
                            val nameColumn = cursor.getColumnIndexOrThrow(Phone.DISPLAY_NAME)
                            val numberColumn = cursor.getColumnIndexOrThrow(Phone.NUMBER)
                            val normalizedColumn = cursor.getColumnIndex(Phone.NORMALIZED_NUMBER)
                            while (cursor.moveToNext() && contacts.size < indexLimit) {
                                signal.throwIfCanceled()
                                val name = cursor.getString(nameColumn).orEmpty()
                                val number = cursor.getString(numberColumn).orEmpty()
                                if (name.isNotBlank() && number.isNotBlank()) {
                                    val contactId = cursor.getLong(idColumn)
                                    val id = "contact:$contactId:$number"
                                    contacts += IndexedContact(
                                        id = id,
                                        contactId = contactId,
                                        name = name,
                                        number = number,
                                        normalizedNumber = if (normalizedColumn >= 0) cursor.getString(normalizedColumn) else null,
                                        document = SearchDocument.create(
                                            id = id,
                                            labels = listOf(name),
                                            aliases = listOf(number),
                                        ),
                                    )
                                }
                            }
                            contacts
                        } ?: throw IOException("Contacts query returned no cursor")
                    val remaining = indexLimit - results.size
                    val withoutPhone = if (remaining > 0) {
                        try {
                            readContactsWithoutPhone(remaining)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        emptyList()
                    }
                    val entries = results + withoutPhone.orEmpty()
                    _index.value = ContactIndexSnapshot(
                        entries = entries.distinctBy { it.id },
                        issue = when {
                            withoutPhone == null -> IndexIssue.Unavailable
                            entries.size >= indexLimit -> IndexIssue.Limited
                            else -> null
                        },
                        indexed = true,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _index.value = ContactIndexSnapshot(issue = IndexIssue.Unavailable, indexed = true)
                }
            }
        }

        private suspend fun readContactsWithoutPhone(limit: Int): List<IndexedContact>? = context.contentResolver.readProvider(
            Contacts.CONTENT_URI,
            arrayOf(Contacts._ID, Contacts.DISPLAY_NAME, Contacts.LOOKUP_KEY),
            selection = "${Contacts.HAS_PHONE_NUMBER} = ?",
            selectionArgs = arrayOf("0"),
            sortOrder = Contacts.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
        ) { cursor, signal ->
            buildList {
                while (size < limit && cursor.moveToNext()) {
                    signal.throwIfCanceled()
                    val name = cursor.getString(1).orEmpty()
                    if (name.isBlank()) continue
                    val contactId = cursor.getLong(0)
                    val id = "contact:$contactId"
                    add(
                        IndexedContact(
                            id = id,
                            contactId = contactId,
                            name = name,
                            number = null,
                            document = SearchDocument.create(id = id, labels = listOf(name)),
                            lookupKey = cursor.getString(2),
                        ),
                    )
                }
            }
        }
    }

internal data class ContactIndexSnapshot(
    val entries: List<IndexedContact> = emptyList(),
    val issue: IndexIssue? = null,
    val indexed: Boolean = false,
)
