package com.simad.global_search.core.startup

import kotlinx.coroutines.CompletableDeferred
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InitialDraw
    @Inject
    constructor() {
        private val drawn = CompletableDeferred<Unit>()

        suspend fun await() = drawn.await()

        fun complete() {
            drawn.complete(Unit)
        }
    }
