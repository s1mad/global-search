package com.simad.global_search.data.rates

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class CurrencyRatesClient internal constructor(createCalls: () -> Call.Factory) {
    private val calls by lazy(createCalls)

    @Inject
    constructor() : this({
        OkHttpClient
            .Builder()
            .connectTimeout(
                4,
                TimeUnit.SECONDS,
            ).readTimeout(
                5,
                TimeUnit.SECONDS,
            ).callTimeout(
                9,
                TimeUnit.SECONDS,
            ).followRedirects(false)
            .followSslRedirects(false)
            .build()
    })

    suspend fun download(url: String): ByteArray {
        val request = Request.Builder().url(url).build()
        return suspendCancellableCoroutine { continuation ->
            val call = calls.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        try {
                            continuation.resume(response.use(::readRates))
                        } catch (failure: IOException) {
                            continuation.resumeWithException(failure)
                        }
                    }
                },
            )
        }
    }

    private fun readRates(response: Response): ByteArray {
        if (response.code != 200) {
            throw IOException("Unexpected HTTP status: ${response.code}")
        }
        val body = response.body ?: throw IOException("Empty rates response")
        return body.byteStream().use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (output.size() <= MAX_BYTES) {
                val count = stream.read(
                    buffer,
                    0,
                    minOf(buffer.size, MAX_BYTES + 1 - output.size()),
                )
                if (count < 0) break
                output.write(buffer, 0, count)
            }
            if (output.size() > MAX_BYTES) {
                throw IOException("Rates response is too large")
            }
            output.toByteArray()
        }
    }

    private companion object {
        const val MAX_BYTES = 262144
    }
}
