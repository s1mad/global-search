package com.simad.global_search.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.simad.global_search.data.index.cancellableProviderQuery
import com.simad.global_search.data.index.providerChanges
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal data class SmsContactNames(
    private val byNumber: Map<String, String> = emptyMap(),
    private val country: String = "",
) {
    val isEmpty: Boolean get() = byNumber.isEmpty()

    operator fun get(address: String): String? = phoneKeys(address, country).firstNotNullOfOrNull(byNumber::get)

    companion object {
        val Empty = SmsContactNames()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
internal class SmsContactDirectory internal constructor(
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    changes: () -> Flow<Unit>,
    private val hasPermission: () -> Boolean,
    private val readNames: suspend () -> SmsContactNames,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ) : this(
        scope,
        dispatcher,
        changes = { context.contentResolver.providerChanges(ContactsContract.AUTHORITY_URI) },
        hasPermission = { context.canReadSms() && context.canReadSmsContacts() },
        readNames = context::readSmsContactNames,
    )

    private data class Access(
        val available: Boolean,
        val generation: Long,
    )

    private data class Snapshot(
        val generation: Long,
        val names: SmsContactNames,
    )

    private val access = MutableStateFlow(Access(available = false, generation = 0))
    private val cached = access
        .flatMapLatest { current ->
            if (!current.available) {
                flowOf(null)
            } else {
                changes().transformLatest<Unit, Snapshot?> {
                    readWithRetry().collect { names -> emit(Snapshot(current.generation, names)) }
                }
            }
        }.flowOn(dispatcher)
        .stateIn(
            scope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0),
            null,
        )

    val entries: Flow<SmsContactNames?> = combine(access, cached) { current, snapshot ->
        if (current.available && hasPermission()) {
            snapshot?.takeIf { it.generation == current.generation }?.names
        } else {
            SmsContactNames.Empty
        }
    }.distinctUntilChanged()

    fun updateAccess(available: Boolean) {
        access.update { if (it.available == available) it else Access(available, it.generation + 1) }
    }

    private fun readWithRetry(): Flow<SmsContactNames> = flow {
        var retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS
        while (hasPermission()) {
            val names = try {
                readNames()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                null
            }
            if (!hasPermission()) break
            if (names != null) {
                emit(names)
                return@flow
            }
            emit(SmsContactNames.Empty)
            delay(retryDelayMillis)
            retryDelayMillis = (retryDelayMillis * 2).coerceAtMost(MAX_RETRY_DELAY_MILLIS)
        }
        emit(SmsContactNames.Empty)
    }

    private companion object {
        const val INITIAL_RETRY_DELAY_MILLIS = 1_000L
        const val MAX_RETRY_DELAY_MILLIS = 60_000L
    }
}

internal fun Context.canReadSmsContacts(): Boolean = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

private suspend fun Context.readSmsContactNames(): SmsContactNames = cancellableProviderQuery { signal ->
    val country = getSystemService(TelephonyManager::class.java)
        ?.networkCountryIso
        ?.takeIf(String::isNotBlank)
        ?.uppercase(Locale.ROOT)
        ?: resources.configuration.locales[0].country
    val names = mutableMapOf<String, String>()
    val cursor = checkNotNull(
        contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.DISPLAY_NAME),
            null,
            null,
            "${Phone.IS_SUPER_PRIMARY} DESC, ${Phone._ID} ASC",
            signal,
        ),
    )
    cursor.use {
        while (it.moveToNext()) {
            signal.throwIfCanceled()
            val name = it.getString(2)?.takeIf(String::isNotBlank) ?: continue
            phoneKeys(it.getString(0).orEmpty(), country).forEach { key -> names.putIfAbsent(key, name) }
            it.getString(1)?.phoneAddress()?.let { key -> names.putIfAbsent(key, name) }
        }
    }
    if (names.isEmpty()) SmsContactNames.Empty else SmsContactNames(names, country)
}

private fun phoneKeys(
    address: String,
    country: String,
): List<String> {
    val number = address.phoneAddress() ?: return emptyList()
    val international = if (country.isEmpty() || number.startsWith('+')) null else PhoneNumberUtils.formatNumberToE164(number, country)
    return listOfNotNull(international, number)
}
