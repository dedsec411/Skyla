package com.skyla.assistant.ears

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.skyla.assistant.brain.Devanagari
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object VoiceNote {
    const val RATE = 16_000
    const val LONGEST_S = 600
    const val GROQ = "https://api.groq.com/openai/v1"

    data class Part(val roman: String, val script: String)

    @Volatile private var pairs: Map<String, String> = emptyMap()

    fun loadPairs(text: String) {
        pairs = text.lines().map { it.split("\t") }.filter { it.size == 2 }.associate { it[0] to it[1] }
    }

    fun decode(ctx: Context, uri: Uri): FloatArray {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw IOException("no audio in this file")
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val info = MediaCodec.BufferInfo()
            val out = Floats()
            var fed = false
            var idle = 0
            while (idle < 500) {
                if (!fed) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    o >= 0 -> {
                        idle = 0
                        val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        val s = b.asShortBuffer()
                        while (s.remaining() >= channels) {
                            var sum = 0
                            repeat(channels) { sum += s.get() }
                            out.add(sum / channels / 32768f)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        if (out.size > rate.toLong() * LONGEST_S) break
                    }
                    else -> idle++
                }
            }
            if (out.size == 0) throw IOException("nothing could be decoded")
            return resample(out.take(), rate, RATE)
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            ex.release()
        }
    }

    private class Floats {
        private var a = FloatArray(1 shl 16)
        var size = 0
            private set

        fun add(v: Float) {
            if (size == a.size) a = a.copyOf(size * 2)
            a[size++] = v
        }

        fun take(): FloatArray = a.copyOf(size)
    }

    fun resample(x: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to) return x
        val ratio = to.toDouble() / from
        val cut = minOf(1.0, ratio) * 0.94
        val half = (12 / minOf(1.0, ratio)).toInt()
        val n = (x.size * ratio).toInt()
        val steps = 256
        val table = Array(steps + 1) { p ->
            val f = p.toDouble() / steps
            val w = DoubleArray(half * 2) { k ->
                val t = k - half + 1 - f
                val s = if (abs(t) < 1e-9) cut else sin(PI * t * cut) / (PI * t)
                s * (0.5 + 0.5 * cos(PI * t / (half + 1)))
            }
            val sum = w.sum()
            FloatArray(w.size) { (w[it] / sum).toFloat() }
        }
        return FloatArray(n) { i ->
            val at = i / ratio
            val base = at.toInt()
            val w = table[((at - base) * steps + 0.5).toInt()]
            var acc = 0f
            for (k in w.indices) {
                val j = base + k - half + 1
                if (j in x.indices) acc += x[j] * w[k]
            }
            acc
        }
    }

    fun level(x: FloatArray): FloatArray {
        var peak = 0f
        for (v in x) peak = maxOf(peak, abs(v))
        if (peak < 0.02f || peak in 0.3f..1f) return x
        val g = minOf(0.6f / peak, 12f)
        return FloatArray(x.size) { x[it] * g }
    }

    fun pieces(x: FloatArray, shortest: Int = RATE * 6, longest: Int = RATE * 13): List<IntRange> {
        val hop = RATE / 50
        val rms = FloatArray(x.size / hop) { i ->
            var s = 0.0
            for (k in i * hop until (i + 1) * hop) s += x[k] * x[k]
            sqrt(s / hop).toFloat()
        }
        val out = mutableListOf<IntRange>()
        var at = 0
        while (at < x.size) {
            if (x.size - at <= longest) {
                out.add(at until x.size)
                break
            }
            var best = at + longest
            var low = Float.MAX_VALUE
            var i = (at + shortest) / hop
            while (i < minOf((at + longest) / hop, rms.size - 5)) {
                var s = 0f
                for (k in -4..4) s += rms[(i + k).coerceIn(0, rms.size - 1)]
                if (s < low) {
                    low = s
                    best = i * hop
                }
                i++
            }
            out.add(at until best)
            at = best
        }
        return out.filter { r ->
            val a = r.first / hop
            val b = minOf(r.last / hop, rms.size - 1)
            b > a && (a..b).maxOf { rms[it] } > 0.004f
        }
    }

    fun both(heard: String): Part {
        val roman = Devanagari.plain(heard)
        val r = roman.split(" ")
        val script = heard.trim().split(Regex("\\s+")).mapIndexed { i, w -> pairs[Devanagari.key(w)] ?: UrduSay.word(r.getOrElse(i) { "" }) ?: r.getOrElse(i) { w } }.joinToString(" ")
        return Part(roman, script)
    }

    fun canAskOnline() = Prefs.aiEnabled && Prefs.keyFor(GROQ).isNotBlank()

    fun online(x: FloatArray): String {
        val edge = "skyla" + System.nanoTime()
        val wav = ByteArrayOutputStream()
        wav.write(VoiceLab.header(x.size * 2))
        for (v in x) {
            val s = (v.coerceIn(-1f, 1f) * 32767f).toInt()
            wav.write(s and 255)
            wav.write(s shr 8 and 255)
        }
        val body = ByteArrayOutputStream()
        fun text(s: String) = body.write(s.toByteArray())
        for ((k, v) in listOf("model" to "whisper-large-v3", "language" to "ur", "temperature" to "0")) text("--$edge\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
        text("--$edge\r\nContent-Disposition: form-data; name=\"file\"; filename=\"note.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
        body.write(wav.toByteArray())
        text("\r\n--$edge--\r\n")
        val c = URL("$GROQ/audio/transcriptions").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.instanceFollowRedirects = false
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$edge")
        c.setRequestProperty("Authorization", "Bearer ${Prefs.keyFor(GROQ)}")
        c.setRequestProperty("User-Agent", "Skyla-Assistant/1.0 (Android)")
        try {
            c.outputStream.use { body.writeTo(it) }
            val code = c.responseCode
            val answer = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw Net.HttpError(code, answer)
            return JSONObject(answer).optString("text").trim()
        } finally {
            c.disconnect()
        }
    }
}
