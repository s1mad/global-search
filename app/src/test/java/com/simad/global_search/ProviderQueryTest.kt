package com.simad.global_search

import com.simad.global_search.data.index.retryProviderRead
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderQueryTest {
    @Test
    fun aMissingCursorIsRetriedOnceAfterAShortDelay() = runTest {
        val attempts = mutableListOf<Long>()
        val result = retryProviderRead {
            attempts.add(currentTime)
            if (attempts.size == 1) null else listOf("result")
        }
        assertEquals(listOf(0L, 150L), attempts)
        assertEquals(listOf("result"), result)
    }

    @Test
    fun aTemporaryReadFailureRetriesOnceAndReturnsTheRecoveredResult() = runTest {
        val attempts = mutableListOf<Long>()
        val result = retryProviderRead {
            attempts.add(currentTime)
            if (attempts.size == 1) throw IOException()
            listOf("result")
        }
        assertEquals(listOf(0L, 150L), attempts)
        assertEquals(listOf("result"), result)
    }

    @Test
    fun aSecondReadFailureIsPropagatedWithoutAnotherRetry() = runTest {
        var attempts = 0
        val failure = IOException()
        val result = runCatching {
            retryProviderRead<Unit> {
                attempts++
                throw failure
            }
        }
        assertSame(failure, result.exceptionOrNull())
        assertEquals(2, attempts)
    }

    @Test
    fun cancellationAndMalformedQueriesAreNotRetried() = runTest {
        for (failure in listOf(CancellationException(), IllegalArgumentException())) {
            var attempts = 0
            val result = runCatching {
                retryProviderRead<Unit> {
                    attempts++
                    throw failure
                }
            }
            assertSame(failure, result.exceptionOrNull())
            assertEquals(1, attempts)
        }
    }

    @Test
    fun anEmptyResultIsFinal() = runTest {
        var attempts = 0
        val result = retryProviderRead {
            attempts++
            emptyList<String>()
        }
        assertEquals(emptyList<String>(), result)
        assertEquals(1, attempts)
        assertEquals(0L, currentTime)
    }

    @Test
    fun twoMissingCursorsLeaveTheSourceUnavailable() = runTest {
        var attempts = 0
        val result = retryProviderRead<Unit> {
            attempts++
            null
        }
        assertNull(result)
        assertEquals(2, attempts)
    }

    @Test
    fun cancellingDuringTheDelayPreventsTheSecondQuery() = runTest {
        var attempts = 0
        val search = launch {
            retryProviderRead<Unit> {
                attempts++
                null
            }
        }
        runCurrent()
        search.cancelAndJoin()
        assertEquals(1, attempts)
    }

    @Test
    fun aPermissionFailureIsNeverRetried() = runTest {
        val failure = SecurityException()
        var attempts = 0
        val result = runCatching {
            retryProviderRead<Unit> {
                attempts++
                throw failure
            }
        }
        assertSame(failure, result.exceptionOrNull())
        assertEquals(1, attempts)
    }
}
