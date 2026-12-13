package com.lucid.player

import kotlin.math.pow

internal object PlaybackTuning {
    const val MAX_LEVEL = 5

    fun clampLevel(level: Int): Int = level.coerceIn(-MAX_LEVEL, MAX_LEVEL)

    fun speedMultiplier(level: Int): Float = 1f + clampLevel(level) * 0.1f

    fun pitchMultiplier(level: Int): Float =
        2.0.pow(clampLevel(level) / 12.0).toFloat()
}
