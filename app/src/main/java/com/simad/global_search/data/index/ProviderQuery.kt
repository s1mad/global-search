package com.simad.global_search.data.index

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.database.StaleDataException
import android.database.sqlite.SQLiteDatabaseLockedException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteTableLockedException
import android.net.Uri
import android.os.CancellationSignal
import android.os.RemoteException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val PROVIDER_RETRY_DELAY_MILLIS = 150L

internal suspend fun <T : Any> retryProviderRead(query: suspend () -> T?): T? {
    try {
        query()?.let { return it }
    } catch (failure: Exception) {
        when (failure) {
            is IOException, is RemoteException, is StaleDataException,
            is SQLiteDatabaseLockedException, is SQLiteTableLockedException, is SQLiteDiskIOException,
            -> Unit

            else -> throw failure
        }
    }
    delay(PROVIDER_RETRY_DELAY_MILLIS)
    return query()
}

internal suspend fun <T : Any> ContentResolver.readProvider(
    uri: Uri,
    projection: Array<String>,
    selection: String? = null,
    selectionArgs: Array<String>? = null,
    sortOrder: String? = null,
    read: (Cursor, CancellationSignal) -> T,
): T? = retryProviderRead {
    cancellableProviderQuery { signal ->
        query(uri, projection, selection, selectionArgs, sortOrder, signal)?.use { read(it, signal) }
    }
}

internal suspend fun <T> cancellableProviderQuery(query: (CancellationSignal) -> T): T = suspendCancellableCoroutine { continuation ->
    val signal = CancellationSignal()
    continuation.invokeOnCancellation { signal.cancel() }
    try {
        signal.throwIfCanceled()
        continuation.resume(query(signal))
    } catch (failure: Exception) {
        continuation.resumeWithException(failure)
    }
}

internal fun ContentResolver.providerChanges(uri: Uri): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    val registered = try {
        registerContentObserver(uri, true, observer)
        true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
    trySend(Unit)
    awaitClose { if (registered) unregisterContentObserver(observer) }
}.conflate()
