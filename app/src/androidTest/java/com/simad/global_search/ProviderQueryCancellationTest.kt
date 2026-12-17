package com.simad.global_search

import android.os.CancellationSignal
import com.simad.global_search.data.index.cancellableProviderQuery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ProviderQueryCancellationTest {
    @Test
    fun cancellingASearchSignalsABlockedProviderQuery() = runBlocking {
        val started = CompletableDeferred<CancellationSignal>()
        val released = CountDownLatch(1)
        val query = launch(Dispatchers.IO) {
            cancellableProviderQuery { signal ->
                signal.setOnCancelListener { released.countDown() }
                started.complete(signal)
                check(released.await(5, TimeUnit.SECONDS))
                signal.throwIfCanceled()
            }
        }

        val signal = withTimeout(5_000) { started.await() }
        query.cancelAndJoin()
        assertTrue(signal.isCanceled)
        assertTrue(released.count == 0L)
    }
}
