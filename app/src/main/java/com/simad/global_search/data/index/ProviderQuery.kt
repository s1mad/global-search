package com.simad.global_search.data.index

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val PROVIDER_RETRY_DELAY_MILLIS = 150L

internal suspend fun <T : Any> retryMissingCursor(query: suspend () -> T?): T? {
    query()?.let { return it }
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
): T? = retryMissingCursor {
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
