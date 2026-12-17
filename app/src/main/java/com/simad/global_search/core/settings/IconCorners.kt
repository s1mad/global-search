package com.simad.global_search.core.settings

object IconCorners {
    const val DEFAULT_SIZE = 60
    const val MIN_SIZE = 40
    const val MAX_SIZE = 80
    const val DEFAULT_RADIUS = 16.8f
    const val MAX_RADIUS = 40f

    internal val sizeRange = MIN_SIZE.toFloat()..MAX_SIZE.toFloat()
    internal val radiusRange = 0f..MAX_RADIUS
    internal const val SIZE_STEPS = (MAX_SIZE - MIN_SIZE) / 2 - 1
    internal const val RADIUS_STEPS = 39

    fun clampSize(size: Int): Int = size.coerceIn(MIN_SIZE, MAX_SIZE)

    internal fun clampSize(size: Float): Float = size.coerceIn(sizeRange)

    internal fun clampRadius(radius: Float): Float = radius.coerceIn(radiusRange)

    internal fun restoreRadius(radius: Float): Float = if (radius.isFinite()) clampRadius(radius) else DEFAULT_RADIUS
}
