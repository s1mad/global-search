package com.simad.global_search

import com.simad.global_search.data.sms.SmsContactDirectory
import com.simad.global_search.data.sms.SmsContactNames
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmsContactDirectoryTest {
    @Test
    fun slowReadKeepsNamesPendingUntilTheDirectoryIsReady() = runTest {
        val delayed = CompletableDeferred<SmsContactNames>()
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { flowOf(Unit) },
            hasPermission = { true },
            readNames = { delayed.await() },
        )
        directory.updateAccess(true)
        val snapshots = mutableListOf<SmsContactNames?>()
        backgroundScope.launch { directory.entries.collect { snapshots.add(it) } }
        runCurrent()
        assertEquals(listOf<SmsContactNames?>(null), snapshots)

        val names = SmsContactNames(mapOf("5550112" to "Alex"))
        delayed.complete(names)
        runCurrent()
        assertEquals(listOf(null, names), snapshots)
    }

    @Test
    fun firstFailureProvidesEmptyNamesBeforeRetrySucceeds() = runTest {
        val firstRead = CompletableDeferred<Unit>()
        var reads = 0
        val names = SmsContactNames(mapOf("5550112" to "Alex"))
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { flowOf(Unit) },
            hasPermission = { true },
            readNames = {
                if (++reads == 1) {
                    firstRead.await()
                    error("Contacts provider unavailable")
                }
                names
            },
        )
        directory.updateAccess(true)
        val snapshots = mutableListOf<SmsContactNames?>()
        backgroundScope.launch { directory.entries.collect { snapshots.add(it) } }
        advanceTimeBy(500)
        assertEquals(1, reads)
        assertEquals(listOf<SmsContactNames?>(null), snapshots)

        firstRead.complete(Unit)
        runCurrent()
        assertEquals(listOf(null, SmsContactNames.Empty), snapshots)

        advanceTimeBy(999)
        assertEquals(1, reads)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, reads)
        assertEquals(listOf(null, SmsContactNames.Empty, names), snapshots)
    }

    @Test
    fun changesKeepEmptyNamesAvailableWhileRecoveryIsPending() = runTest {
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val recovered = CompletableDeferred<SmsContactNames>()
        var reads = 0
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { changes.onStart { emit(Unit) } },
            hasPermission = { true },
            readNames = {
                if (++reads == 1) error("Contacts provider unavailable")
                recovered.await()
            },
        )
        directory.updateAccess(true)
        val snapshots = mutableListOf<SmsContactNames?>()
        backgroundScope.launch { directory.entries.collect { snapshots.add(it) } }
        runCurrent()
        val withoutNames = listOf(null, SmsContactNames.Empty)
        assertEquals(withoutNames, snapshots)

        repeat(3) {
            assertTrue(changes.tryEmit(Unit))
            runCurrent()
            assertEquals(withoutNames, snapshots)
        }
        assertEquals(4, reads)

        val names = SmsContactNames(mapOf("5550112" to "Alex"))
        recovered.complete(names)
        runCurrent()
        assertEquals(withoutNames + names, snapshots)
    }

    @Test
    fun persistentFailureProvidesEmptyNamesAndSlowsRetriesUntilUnsubscribed() = runTest {
        val attempts = mutableListOf<Long>()
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { flowOf(Unit) },
            hasPermission = { true },
            readNames = {
                attempts.add(currentTime)
                error("Contacts provider unavailable")
            },
        )
        directory.updateAccess(true)
        val snapshots = mutableListOf<SmsContactNames?>()
        val search = backgroundScope.launch { directory.entries.collect { snapshots.add(it) } }
        advanceTimeBy(183_001)
        assertEquals(listOf(null, SmsContactNames.Empty), snapshots)
        val expected = listOf(0L, 1_000L, 3_000L, 7_000L, 15_000L, 31_000L, 63_000L, 123_000L, 183_000L)
        assertEquals(expected, attempts)

        search.cancel()
        advanceTimeBy(120_000)
        assertEquals(expected, attempts)
    }

    @Test
    fun consecutiveSearchesReuseNamesUntilContactsChange() = runTest {
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var reads = 0
        var name = "Alex"
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { changes.onStart { emit(Unit) } },
            hasPermission = { true },
            readNames = {
                reads++
                SmsContactNames(mapOf("5550112" to name))
            },
        )
        directory.updateAccess(true)
        var last: String? = null
        repeat(3) {
            val search = backgroundScope.launch { directory.entries.collect { last = it?.get("555-0112") } }
            runCurrent()
            assertEquals("Alex", last)
            search.cancel()
            runCurrent()
        }
        assertEquals(1, reads)

        backgroundScope.launch { directory.entries.collect { last = it?.get("5550112") } }
        runCurrent()
        name = "Sam"
        assertTrue(changes.tryEmit(Unit))
        runCurrent()
        assertEquals("Sam", last)
        assertEquals(2, reads)
    }

    @Test
    fun lostPermissionDuringFailureStopsRetriesAndAllowsRegrant() = runTest {
        var reads = 0
        var canRead = true
        val names = SmsContactNames(mapOf("5550112" to "Alex"))
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { flowOf(Unit) },
            hasPermission = { canRead },
            readNames = {
                if (++reads == 1) {
                    canRead = false
                    throw SecurityException()
                }
                names
            },
        )
        directory.updateAccess(true)
        var last: SmsContactNames? = null
        backgroundScope.launch { directory.entries.collect { last = it } }
        advanceTimeBy(120_000)
        assertEquals(SmsContactNames.Empty, last)
        assertEquals(1, reads)

        directory.updateAccess(false)
        runCurrent()
        canRead = true
        directory.updateAccess(true)
        runCurrent()
        assertEquals(names, last)
        assertEquals(2, reads)
    }

    @Test
    fun revocationClearsNamesAndCancelsReadingBeforeRegrant() = runTest {
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val delayed = CompletableDeferred<Unit>()
        var canRead = true
        var reads = 0
        var cancelled = false
        val directory = SmsContactDirectory(
            backgroundScope,
            StandardTestDispatcher(testScheduler),
            changes = { changes.onStart { emit(Unit) } },
            hasPermission = { canRead },
            readNames = {
                if (++reads == 2) {
                    try {
                        delayed.await()
                    } finally {
                        cancelled = !delayed.isCompleted
                    }
                }
                SmsContactNames(mapOf("5550112" to "Name $reads"))
            },
        )
        var last: String? = null
        backgroundScope.launch { directory.entries.collect { last = it?.get("5550112") } }
        directory.updateAccess(true)
        runCurrent()
        assertEquals("Name 1", last)

        assertTrue(changes.tryEmit(Unit))
        runCurrent()
        canRead = false
        directory.updateAccess(false)
        runCurrent()
        assertTrue(cancelled)
        assertNull(last)

        canRead = true
        directory.updateAccess(true)
        runCurrent()
        assertEquals("Name 3", last)
    }
}
