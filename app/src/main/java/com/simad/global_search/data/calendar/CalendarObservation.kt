package com.simad.global_search.data.calendar

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal suspend fun observeCalendar(
    active: Flow<Boolean>,
    changes: Flow<*>,
    refresh: suspend () -> Unit,
    tick: () -> Unit,
    stop: suspend () -> Unit,
) {
    active.distinctUntilChanged().collectLatest { observing ->
        if (observing) {
            coroutineScope {
                launch { changes.collectLatest { refresh() } }
                while (isActive) {
                    tick()
                    delay(60_000)
                }
            }
        } else {
            stop()
        }
    }
}
