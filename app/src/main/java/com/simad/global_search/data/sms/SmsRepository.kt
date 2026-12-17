package com.simad.global_search.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony.Sms
import androidx.core.content.ContextCompat
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.index.cancellableProviderQuery
import com.simad.global_search.data.index.providerChanges
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject
import javax.inject.Singleton

internal data class SmsSearchResults(
    val messages: List<SmsMatch> = emptyList(),
    val issue: IndexIssue? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
internal class SmsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val contactDirectory: SmsContactDirectory,
    ) {
        private val resolver = context.contentResolver
        private val access = MutableStateFlow(hasPermission())

        init {
            contactDirectory.updateAccess(access.value && context.canReadSmsContacts())
        }

        fun hasPermission(): Boolean = context.canReadSms()

        fun refreshAccess(
            smsGranted: Boolean,
            contactsGranted: Boolean,
        ) {
            contactDirectory.updateAccess(smsGranted && contactsGranted)
            access.value = smsGranted
        }

        fun search(query: String): Flow<SmsSearchResults> {
            if (query.isBlank()) return flowOf(SmsSearchResults())
            val search = SmsSearch(query)
            return access
                .flatMapLatest { granted ->
                    if (granted) {
                        combine(resolver.providerChanges(Sms.CONTENT_URI), contactDirectory.entries) { _, names -> names }
                            .transformLatest { names -> if (names != null) emit(read(search, names)) }
                    } else {
                        flowOf(SmsSearchResults())
                    }
                }.flowOn(ioDispatcher)
        }

        private suspend fun read(
            search: SmsSearch,
            names: SmsContactNames,
        ): SmsSearchResults {
            if (!hasPermission()) return SmsSearchResults()
            val contacts = if (context.canReadSmsContacts()) names else SmsContactNames.Empty
            return try {
                val results = cancellableProviderQuery { signal ->
                    val matches = mutableListOf<SmsMatch>()
                    val namesByAddress = mutableMapOf<String, String?>()
                    val cursor = resolver.query(
                        Sms.CONTENT_URI,
                        arrayOf(Sms._ID, Sms.ADDRESS, Sms.BODY, Sms.DATE),
                        "${Sms.TYPE} IN (?, ?)",
                        arrayOf(Sms.MESSAGE_TYPE_INBOX.toString(), Sms.MESSAGE_TYPE_SENT.toString()),
                        "${Sms.DATE} DESC, ${Sms._ID} DESC",
                        signal,
                    ) ?: return@cancellableProviderQuery SmsSearchResults(issue = IndexIssue.Unavailable)
                    cursor.use {
                        val id = it.getColumnIndexOrThrow(Sms._ID)
                        val address = it.getColumnIndexOrThrow(Sms.ADDRESS)
                        val body = it.getColumnIndexOrThrow(Sms.BODY)
                        val date = it.getColumnIndexOrThrow(Sms.DATE)
                        while (matches.size < MAX_RESULTS && it.moveToNext()) {
                            signal.throwIfCanceled()
                            val participant = it.getString(address).orEmpty().trim()
                            if (!contacts.isEmpty && participant !in namesByAddress) namesByAddress[participant] = contacts[participant]
                            val name = namesByAddress[participant]
                            val excerpt = search.excerpt(it.getString(body).orEmpty(), participant, name) ?: continue
                            matches += SmsMatch(it.getLong(id), participant, it.getLong(date), name, excerpt.text, excerpt.matches)
                        }
                    }
                    SmsSearchResults(matches)
                }
                when {
                    !hasPermission() -> SmsSearchResults()
                    !contacts.isEmpty && !context.canReadSmsContacts() -> read(search, SmsContactNames.Empty)
                    else -> results
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                SmsSearchResults(issue = IndexIssue.Unavailable.takeIf { hasPermission() })
            }
        }

        private companion object {
            const val MAX_RESULTS = 100
        }
    }

internal fun Context.canReadSms(): Boolean = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
