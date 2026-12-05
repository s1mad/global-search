package com.simad.global_search.data.rates

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import com.simad.global_search.core.math.currency.CurrencyRatesState
import com.simad.global_search.core.math.currency.RateSnapshot
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.data.rates.CurrencyRates
import com.simad.global_search.data.rates.CurrencyRatesClient
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CurrencyRepository
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val timeSource: Clock,
        private val client: CurrencyRatesClient,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val storage = context.getSharedPreferences(
            "currency_rates",
            Context.MODE_PRIVATE,
        )
        private val mutex = Mutex()
        private val attempted = mutableMapOf<RateSource, Long>()

        fun cached(source: RateSource): RateSnapshot? = try {
            storage
                .getString(
                    source.name,
                    null,
                )?.let {
                    CurrencyRates.parse(
                        bytes = Base64.decode(
                            it,
                            Base64.NO_WRAP,
                        ),
                        source = source,
                        fetchedOn = dateAt(storage.getLong("${source.name}_fetched", 0)),
                    )
                }
        } catch (_: IllegalArgumentException) {
            null
        }

        suspend fun refresh(source: RateSource): CurrencyRatesState = scope
            .async(ioDispatcher) {
                mutex.withLock {
                    val previous = cached(source)
                    val now = timeSource.millis()
                    val fetched = storage.getLong(
                        "${source.name}_fetched",
                        0,
                    )
                    val ttl = if (source == RateSource.COINBASE) 300_000L else 21_600_000L
                    if (previous != null && now - fetched in 0..ttl) {
                        return@withLock CurrencyRatesState(
                            previous,
                            true,
                        )
                    }
                    if (now - (attempted[source] ?: 0) in 0..60_000) {
                        return@withLock CurrencyRatesState(
                            previous,
                            true,
                        )
                    }
                    attempted[source] = now
                    try {
                        val bytes = client.download(source.url)
                        val snapshot = requireNotNull(
                            CurrencyRates.parse(
                                bytes = bytes,
                                source = source,
                                fetchedOn = dateAt(now),
                            ),
                        )
                        storage.edit {
                            putString(
                                source.name,
                                Base64.encodeToString(bytes, Base64.NO_WRAP),
                            )
                            putLong("${source.name}_fetched", now)
                        }
                        CurrencyRatesState(
                            snapshot,
                            false,
                        )
                    } catch (_: java.io.IOException) {
                        CurrencyRatesState(
                            previous,
                            true,
                        )
                    } catch (_: IllegalArgumentException) {
                        CurrencyRatesState(
                            previous,
                            true,
                        )
                    }
                }
            }.await()

        private fun dateAt(timestamp: Long) = Instant.ofEpochMilli(timestamp).atOffset(ZoneOffset.UTC).toLocalDate()
    }
