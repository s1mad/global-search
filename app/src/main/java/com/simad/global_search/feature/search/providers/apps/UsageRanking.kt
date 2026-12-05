package com.simad.global_search.feature.search.providers.apps

import com.simad.global_search.core.settings.Usage
import kotlin.math.ln

object UsageRanking {
    fun boost(
        usage: Usage?,
        now: Long,
    ): Int {
        if (usage == null) return 0
        val ageDays = ((now - usage.lastLaunch).coerceAtLeast(0) / 86_400_000.0)
        return (ln(usage.count.coerceAtLeast(0) + 1.0) * 12 + 40 / (1 + ageDays)).toInt().coerceIn(
            0,
            99,
        )
    }
}
