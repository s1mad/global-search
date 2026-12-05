package com.simad.global_search

import com.simad.global_search.data.rates.CurrencyRatesClient
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class CurrencyRatesClientTest {
    @Test
    fun createsOneFactoryOnDemandForConcurrentDownloads() = runBlocking {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setBody("rates")) }
            val creations = AtomicInteger()
            val client = CurrencyRatesClient {
                creations.incrementAndGet()
                OkHttpClient()
            }
            assertEquals(0, creations.get())

            val url = server.url("/rates").toString()
            val downloads = List(2) { async(Dispatchers.IO) { client.download(url).decodeToString() } }

            assertEquals(listOf("rates", "rates"), downloads.awaitAll())
            assertEquals(1, creations.get())
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun downloadsACompleteResponse() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("rates"))
            val bytes = CurrencyRatesClient().download(server.url("/rates").toString())
            assertEquals(
                "rates",
                bytes.decodeToString(),
            )
        }
    }

    @Test
    fun rejectsHttpErrorsAndOversizedResponses() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(500))
            server.enqueue(MockResponse().setBody("x".repeat(262145)))
            val client = CurrencyRatesClient()
            repeat(2) {
                try {
                    client.download(server.url("/rates").toString())
                    fail("Invalid response was accepted")
                } catch (_: IOException) {
                    assertTrue(currentCoroutineContext().isActive)
                }
            }
        }
    }

    @Test
    fun cancellingAStalledResponseCancelsTheHttpCallPromptly() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val http = OkHttpClient()
            var call: okhttp3.Call? = null
            val client = CurrencyRatesClient {
                Call.Factory { request -> http.newCall(request).also { call = it } }
            }
            val pending = launch { client.download(server.url("/rates").toString()) }
            yield()
            assertNotNull(
                withContext(Dispatchers.IO) {
                    server.takeRequest(
                        2,
                        TimeUnit.SECONDS,
                    )
                },
            )
            withTimeout(1000) { pending.cancelAndJoin() }
            assertTrue(call!!.isCanceled())
        }
    }
}
