package com.skyla.assistant.ears

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.skyla.assistant.brain.CommandParser
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import kotlin.math.sqrt

class ListenEngine(context: Context, private val listener: Listener) {

    interface Listener {
        fun onWake(keyword: String)
        fun onPartial(text: String)
        fun onFinal(text: String, fromWake: Boolean)
        fun onEngineError(message: String)
    }

    enum class Phase { IDLE, WAKE, COMMAND, PAUSED }

    private val ctx = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    @Volatile var phase = Phase.IDLE
        private set
    @Volatile private var running = false
    @Volatile private var resetKws = true
    @Volatile private var newCommand = false
    @Volatile private var pendingReplay: FloatArray? = null
    @Volatile private var commandFromWake = false
    private var thread: Thread? = null
    private var kws: KeywordSpotter? = null
    private var kwsStream: OnlineStream? = null
    private var kwsSensitivity = -1f
    private var asr: OnlineRecognizer? = null
    private var asrStream: OnlineStream? = null
    private var vad: Vad? = null
    private val ring = FloatArray((SAMPLE_RATE * 2.5f).toInt())
    private var ringPos = 0
    private var ringFilled = 0
    @Volatile var ready = false
        private set
    @Volatile private var cmdHeard = false

    fun heardSpeech(): Boolean = cmdHeard

    @Volatile private var lastLoud = 0L
    private var lastVoice = 0L
    @Volatile private var noiseFloor = 0.003

    fun quietForMs(): Long = System.currentTimeMillis() - lastLoud
    private val injected = java.util.concurrent.ConcurrentLinkedQueue<FloatArray>()

    fun inject(path: String): Boolean {
        return try {
            val bytes = java.io.File(path).readBytes()
            val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            var rate = SAMPLE_RATE
            var channels = 1
            var dataStart = -1
            var dataLen = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val len = bb.getInt(pos + 4)
                if (id == "fmt ") {
                    channels = bb.getShort(pos + 10).toInt()
                    rate = bb.getInt(pos + 12)
                } else if (id == "data") {
                    dataStart = pos + 8
                    dataLen = minOf(len, bytes.size - dataStart)
                    break
                }
                pos += 8 + len + (len and 1)
            }
            if (dataStart < 0) return false
            val frames = dataLen / (2 * channels)
            val mono = FloatArray(frames) { i -> bb.getShort(dataStart + i * 2 * channels) / 32768f }
            val audio = if (rate == SAMPLE_RATE) mono else FloatArray((frames.toLong() * SAMPLE_RATE / rate).toInt()) { i ->
                val src = i.toDouble() * rate / SAMPLE_RATE
                val a = src.toInt().coerceAtMost(frames - 1)
                val b = (a + 1).coerceAtMost(frames - 1)
                val f = (src - a).toFloat()
                mono[a] * (1 - f) + mono[b] * f
            }
            val padded = FloatArray(SAMPLE_RATE / 2 + audio.size + SAMPLE_RATE * 2)
            System.arraycopy(audio, 0, padded, SAMPLE_RATE / 2, audio.size)
            var i = 0
            while (i < padded.size) {
                injected.add(padded.copyOfRange(i, minOf(i + SAMPLE_RATE / 10, padded.size)))
                i += SAMPLE_RATE / 10
            }
            SkylaLog.add("TEST", "injected ${audio.size * 1000L / SAMPLE_RATE} ms of audio from ${java.io.File(path).name}")
            true
        } catch (t: Throwable) {
            SkylaLog.error("TEST", t)
            false
        }
    }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "skyla-ears").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        running = false
        thread?.join(2000)
        thread = null
    }

    fun listenForWake() {
        resetKws = true
        phase = Phase.WAKE
    }

    fun listenForCommand() {
        pendingReplay = null
        commandFromWake = false
        newCommand = true
        phase = Phase.COMMAND
    }

    fun pause() {
        phase = Phase.PAUSED
    }

    private fun buildKws() {
        val s = Prefs.wakeSensitivity.coerceIn(0f, 1f)
        val cfg = KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "models/kws/encoder.onnx",
                    decoder = "models/kws/decoder.onnx",
                    joiner = "models/kws/joiner.onnx"
                ),
                tokens = "models/kws/tokens.txt",
                numThreads = 1,
                modelType = "zipformer2"
            ),
            maxActivePaths = 4,
            keywordsFile = "models/kws/keywords.txt",
            keywordsScore = 1.0f + s * 0.8f,
            keywordsThreshold = (0.30f - s * 0.25f).coerceAtLeast(0.05f),
            numTrailingBlanks = 1
        )
        kwsStream?.release()
        kwsStream = null
        kws?.release()
        kws = KeywordSpotter(ctx.assets, cfg)
        kwsSensitivity = s
        resetKws = true
    }

    private fun buildAsr() {
        val cfg = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "models/asr/encoder.onnx",
                    decoder = "models/asr/decoder.onnx",
                    joiner = "models/asr/joiner.onnx"
                ),
                tokens = "models/asr/tokens.txt",
                numThreads = 2
            ),
            enableEndpoint = false,
            decodingMethod = "greedy_search"
        )
        asr = OnlineRecognizer(ctx.assets, cfg)
    }

    private fun buildVad() {
        val cfg = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "models/vad/silero_vad.onnx",
                threshold = 0.5f,
                minSilenceDuration = 0.25f,
                minSpeechDuration = 0.1f,
                windowSize = 512,
                maxSpeechDuration = 30f
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1
        )
        vad = Vad(ctx.assets, cfg)
    }

    private fun pushRing(samples: FloatArray) {
        for (v in samples) {
            ring[ringPos] = v
            ringPos = (ringPos + 1) % ring.size
        }
        ringFilled = minOf(ring.size, ringFilled + samples.size)
    }

    private fun snapshotRing(): FloatArray {
        val out = FloatArray(ringFilled)
        val start = (ringPos - ringFilled + ring.size) % ring.size
        for (i in 0 until ringFilled) out[i] = ring[(start + i) % ring.size]
        return out
    }

    @SuppressLint("MissingPermission")
    private fun openRecord(): AudioRecord? {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        for (source in intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
            try {
                val r = AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, 12800))
                if (r.state == AudioRecord.STATE_INITIALIZED) {
                    r.startRecording()
                    if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) return r
                }
                r.release()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private val QUIET_RMS = 0.002

    private val trailing = setOf(
        "to", "that", "saying", "say", "says", "for", "about", "at", "in", "on", "with", "my", "the", "a", "an", "and", "or",
        "but", "of", "by", "from", "is", "are", "note", "message", "text", "call", "open", "play", "search", "remind", "set",
        "send", "tell", "whatsapp", "called", "named", "me", "into", "than", "then", "so", "like", "until", "till", "write", "add"
    )

    private fun unfinished(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        if (t.endsWith(",") || t.endsWith("-")) return true
        val last = t.lowercase().trimEnd('.', '?', '!', ',').split(Regex("\\s+")).lastOrNull() ?: return false
        return last in trailing
    }

    private var quietMs = 0L
    private var gated = false
    private val preRoll = ArrayDeque<FloatArray>()

    private fun loop() {
        val t0 = System.currentTimeMillis()
        try {
            buildKws()
            buildVad()
            buildAsr()
            ready = true
            SkylaLog.add("ENGINE", "ears ready in ${System.currentTimeMillis() - t0} ms")
        } catch (t: Throwable) {
            SkylaLog.error("ENGINE", t)
            main.post { listener.onEngineError("Couldn't load my offline ears: ${t.message}") }
            running = false
            return
        }
        var rec: AudioRecord? = null
        val buf = ShortArray(SAMPLE_RATE / 10)
        var vadBuf = FloatArray(0)
        var lastText = ""
        var failures = 0
        var cmdStart = 0L
        var lastSpeech = 0L
        var speechSeen = false
        var lastLevelPost = 0L
        while (running) {
            val ph = phase
            if (ph == Phase.PAUSED || ph == Phase.IDLE) {
                if (rec != null) {
                    try {
                        rec.stop()
                    } catch (_: Throwable) {
                    }
                    rec.release()
                    rec = null
                    ringFilled = 0
                }
                Thread.sleep(40)
                continue
            }
            val inj = injected.poll()
            if (inj != null) {
                Thread.sleep(100)
            }
            if (inj == null && rec == null) {
                rec = openRecord()
                if (rec == null) {
                    failures++
                    if (failures == 10) {
                        SkylaLog.add("ENGINE", "microphone unavailable")
                        main.post { listener.onEngineError("I can't reach the microphone right now.") }
                    }
                    Thread.sleep(500)
                    continue
                }
                failures = 0
            }
            val n = if (inj != null) inj.size else rec!!.read(buf, 0, buf.size)
            if (inj == null && n <= 0) {
                if (n == AudioRecord.ERROR_DEAD_OBJECT || n == AudioRecord.ERROR_INVALID_OPERATION) {
                    try {
                        rec?.release()
                    } catch (_: Throwable) {
                    }
                    rec = null
                }
                Thread.sleep(20)
                continue
            }
            val samples = inj ?: FloatArray(n) { buf[it] / 32768f }
            var acc = 0.0
            for (f in samples) acc += f * f
            try {
                if (ph == Phase.WAKE) {
                    pushRing(samples)
                    val rms = sqrt(acc / samples.size.coerceAtLeast(1))
                    noiseFloor = if (rms < noiseFloor) noiseFloor * 0.9 + rms * 0.1 else noiseFloor * 0.995 + rms * 0.005
                    if (inj == null && rms < QUIET_RMS) quietMs += samples.size * 1000L / SAMPLE_RATE else quietMs = 0
                    if (quietMs >= 1500) {
                        if (!gated) gated = true
                        preRoll.addLast(samples)
                        while (preRoll.size > 3) preRoll.removeFirst()
                        continue
                    }
                    if (Prefs.wakeSensitivity != kwsSensitivity) buildKws()
                    val k = kws ?: continue
                    if (resetKws || kwsStream == null || gated) {
                        kwsStream?.release()
                        kwsStream = k.createStream()
                        resetKws = false
                    }
                    val s = kwsStream!!
                    if (gated) {
                        gated = false
                        for (c in preRoll) s.acceptWaveform(c, SAMPLE_RATE)
                        preRoll.clear()
                    }
                    s.acceptWaveform(samples, SAMPLE_RATE)
                    while (k.isReady(s)) {
                        k.decode(s)
                        val r = k.getResult(s)
                        if (r.keyword.isNotBlank()) {
                            k.reset(s)
                            pendingReplay = snapshotRing()
                            commandFromWake = true
                            lastLoud = System.currentTimeMillis()
                            newCommand = true
                            phase = Phase.COMMAND
                            val kw = r.keyword
                            main.post { listener.onWake(kw) }
                            break
                        }
                    }
                } else if (ph == Phase.COMMAND) {
                    val crms = sqrt(acc / samples.size.coerceAtLeast(1))
                    if (crms > maxOf(0.006, noiseFloor * 4.0)) {
                        lastLoud = System.currentTimeMillis()
                        lastVoice = lastLoud
                    }
                    val a = asr ?: continue
                    val v = vad ?: continue
                    val now = System.currentTimeMillis()
                    if (newCommand || asrStream == null) {
                        newCommand = false
                        asrStream?.release()
                        asrStream = a.createStream()
                        v.reset()
                        vadBuf = FloatArray(0)
                        lastText = ""
                        speechSeen = false
                        cmdHeard = false
                        cmdStart = now
                        lastSpeech = now
                        lastVoice = now
                        pendingReplay?.let { rep ->
                            if (rep.isNotEmpty()) asrStream!!.acceptWaveform(rep, SAMPLE_RATE)
                        }
                        pendingReplay = null
                    }
                    if (now - lastLevelPost > 60) {
                        SkylaState.level((sqrt(acc / n).toFloat() * 6f).coerceIn(0f, 1f))
                        lastLevelPost = now
                    }
                    val s = asrStream!!
                    s.acceptWaveform(samples, SAMPLE_RATE)
                    while (a.isReady(s)) a.decode(s)
                    val raw = a.getResult(s).text.trim()
                    val shown = if (commandFromWake) CommandParser.stripWake(raw) else raw
                    if (raw != lastText) {
                        if (shown.isNotBlank() && raw.length > lastText.length) lastSpeech = now
                        lastText = raw
                        main.post { listener.onPartial(shown) }
                    }
                    val merged = FloatArray(vadBuf.size + samples.size)
                    System.arraycopy(vadBuf, 0, merged, 0, vadBuf.size)
                    System.arraycopy(samples, 0, merged, vadBuf.size, samples.size)
                    var off = 0
                    while (merged.size - off >= 512) {
                        v.acceptWaveform(merged.copyOfRange(off, off + 512))
                        if (v.isSpeechDetected()) {
                            speechSeen = true
                            cmdHeard = true
                            lastSpeech = now
                            lastVoice = now
                        }
                        off += 512
                    }
                    vadBuf = merged.copyOfRange(off, merged.size)
                    while (!v.empty()) v.pop()
                    if (shown.isNotBlank()) cmdHeard = true
                    if (!speechSeen && shown.isNotBlank()) speechSeen = true
                    val elapsed = now - cmdStart
                    val pause = if (unfinished(shown)) maxOf(Prefs.endPauseMs.toLong() * 2, 1600L) else Prefs.endPauseMs.toLong()
                    val wait = Prefs.listenWaitSec * 1000L
                    val wakeOnly = commandFromWake && elapsed >= 1400 && now - lastVoice >= 1100 && shown.isBlank()
                    val done = wakeOnly || (speechSeen && now - lastSpeech >= pause) || (!speechSeen && elapsed >= wait) || elapsed >= 20_000
                    if (done) {
                        phase = Phase.PAUSED
                        s.acceptWaveform(FloatArray((SAMPLE_RATE * 1.6f).toInt()), SAMPLE_RATE)
                        while (a.isReady(s)) a.decode(s)
                        val fin = a.getResult(s).text.trim()
                        val fromWake = commandFromWake
                        SkylaLog.add("HEARD", "\"$fin\" (${elapsed} ms, ${if (speechSeen) "speech" else "no speech"})")
                        asrStream?.release()
                        asrStream = null
                        main.post { listener.onFinal(fin, fromWake) }
                    }
                }
            } catch (t: Throwable) {
                SkylaLog.error("ENGINE", t)
                resetKws = true
                newCommand = true
            }
        }
        try {
            rec?.stop()
        } catch (_: Throwable) {
        }
        rec?.release()
        kwsStream?.release()
        asrStream?.release()
        kws?.release()
        asr?.release()
        vad?.release()
        kwsStream = null
        asrStream = null
        kws = null
        asr = null
        vad = null
        ready = false
    }

    companion object {
        const val SAMPLE_RATE = 16000
    }
}
