package com.skyla.assistant.ears

import java.nio.ByteBuffer
import kotlin.math.sqrt

/** One normalized centroid. Never persist the individual utterances. */
internal class SpeakerProfile private constructor(private val center: FloatArray) {
    private fun similarity(vector: FloatArray?): Float {
        if (vector == null || vector.size != center.size) return -1f
        val unit = normalize(vector) ?: return -1f
        var dot = 0f
        for (i in center.indices) dot += center[i] * unit[i]
        return dot
    }

    fun matches(vector: FloatArray?) = similarity(vector) >= 0.55f
    fun consistent(vector: FloatArray?) = similarity(vector) >= 0.42f

    fun encode(): ByteArray = ByteBuffer.allocate(center.size * 4).apply {
        for (n in center) putFloat(n)
    }.array()

    companion object {
        private fun normalize(x: FloatArray): FloatArray? {
            if (x.size !in 1..1024 || x.any { !it.isFinite() }) return null
            val length = sqrt(x.sumOf { it.toDouble() * it }).toFloat()
            if (!length.isFinite() || length < 1e-6f) return null
            return FloatArray(x.size) { x[it] / length }
        }

        fun from(samples: List<FloatArray>): SpeakerProfile? {
            val first = samples.firstOrNull() ?: return null
            if (first.size !in 1..1024) return null
            val sum = FloatArray(first.size)
            for (sample in samples) {
                if (sample.size != sum.size) return null
                val unit = normalize(sample) ?: return null
                for (i in sum.indices) sum[i] += unit[i]
            }
            return normalize(sum)?.let(::SpeakerProfile)
        }

        fun decode(bytes: ByteArray): SpeakerProfile? {
            if (bytes.size !in 4..4096 || bytes.size % 4 != 0) return null
            val buffer = ByteBuffer.wrap(bytes)
            return normalize(FloatArray(bytes.size / 4) { buffer.float })?.let(::SpeakerProfile)
        }
    }
}
