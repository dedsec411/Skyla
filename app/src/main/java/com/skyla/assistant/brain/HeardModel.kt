package com.skyla.assistant.brain

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp

object HeardModel {
    private class Net(val labels: List<String>, val grams: Map<String, Int>, val bias: FloatArray, val weights: ByteArray, val scale: Float)

    @Volatile private var net: Net? = null

    fun load(stream: InputStream) {
        net = DataInputStream(stream.buffered()).use { d ->
            val size = d.readInt()
            val scale = d.readFloat()
            val head = ByteArray(size).also { d.readFully(it) }.toString(Charsets.UTF_8).split("\n")
            val labels = head[0].split("\t")
            val grams = head[1].split("\t").withIndex().associate { (i, g) -> g to i }
            val bias = FloatArray(labels.size) { d.readFloat() }
            val weights = ByteArray(labels.size * grams.size).also { d.readFully(it) }
            Net(labels, grams, bias, weights, scale)
        }
    }

    fun guess(sounds: String): Pair<String, Float>? {
        val n = net ?: return null
        if (sounds.length !in 3..45) return null
        val s = "^$sounds$"
        val hit = HashSet<Int>()
        for (len in 1..4) for (i in 0..s.length - len) n.grams[s.substring(i, i + len)]?.let { hit.add(it) }
        val width = n.grams.size
        val score = FloatArray(n.labels.size) { c ->
            var sum = 0
            for (g in hit) sum += n.weights[c * width + g]
            n.bias[c] + sum * n.scale
        }
        val top = score.indices.maxByOrNull { score[it] } ?: return null
        var total = 0.0
        for (v in score) total += exp((v - score[top]).toDouble())
        return n.labels[top] to (1.0 / total).toFloat()
    }
}
