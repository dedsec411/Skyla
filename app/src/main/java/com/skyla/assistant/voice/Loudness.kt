package com.skyla.assistant.voice

import kotlin.math.abs
import kotlin.math.sqrt

internal fun evenGain(samples: FloatArray): Float {
    var sum = 0.0
    var n = 0
    var peak = 0f
    for (v in samples) {
        val a = abs(v)
        if (a > peak) peak = a
        if (a > 0.01f) {
            sum += (v * v).toDouble()
            n++
        }
    }
    if (n < 800) return 1f
    return minOf((0.13 / sqrt(sum / n)).toFloat().coerceIn(0.6f, 2.5f), 0.95f / peak)
}
