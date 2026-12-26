package com.skyla.assistant.ears

import com.skyla.assistant.core.ArmourAudio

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
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.skyla.assistant.brain.CommandEndpoint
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
        fun onEarsReady()
    }

    enum class Phase { IDLE, WAKE, COMMAND, ENROLL, PAUSED }

    private val ctx = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    @Volatile var phase = Phase.IDLE
        private set
    @Volatile private var running = false
    @Volatile private var generation = 0

    // Discard callbacks from audio captured before cancellation or a new turn.
    @Synchronized private fun advance(session: Int, next: Phase): Boolean {
        if (generation != session || !running) return false
        phase = next
        return true
    }
    @Volatile private var resetKws = true
    @Volatile private var newCommand = false
    @Volatile private var pendingReplay: FloatArray? = null
    @Volatile private var commandFromWake = false
    @Volatile private var answering = false
    private var thread: Thread? = null
    private var kws: KeywordSpotter? = null
    private var kwsStream: OnlineStream? = null
    private var kwsSensitivity = -1f
    private var wakeList = ""
    private var kwsName = ""
    @Volatile private var asr: OnlineRecognizer? = null
    @Volatile var lastLoudness = 0
        private set
    @Volatile var lastHadSpeech = false
        private set
    private var refusedAt = 0L
    @Volatile var lastVoiceAt = 0L
        private set
    @Volatile var lastEar = ""
        private set
    private val quickEar = QuickEar(context.applicationContext)
    private val quickWorker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread({
        runCatching { android.os.Process.setThreadPriority(-8) }
        r.run()
    }, "skyla-quick").apply { isDaemon = true } }
    private var quickJob: java.util.concurrent.Future<String>? = null
    private var quickFor = 0
    private var leadSize = 0
    private var asrStream: OnlineStream? = null
    private var vad: Vad? = null
    private var speaker: SpeakerEmbeddingExtractor? = null
    private var enrollmentSession = -1
    private var enrollmentFrames = 0
    private var cachedVoice: String? = null
    private var bluetoothProfile = false
    private var owner: SpeakerProfile? = null
    private val speakerGate = SpeakerGate(::matchesOwner)

    private fun matchesOwner(pcm: FloatArray): Boolean {
        // Fail closed on missing models, invalidated keys and malformed profiles.
        val sealed = (if (bluetoothProfile) Prefs.sealedBluetoothVoice else Prefs.sealedVoice) ?: return false
        if (cachedVoice != sealed) {
            owner = VoiceStore.read(sealed, bluetoothProfile)
            cachedVoice = sealed
        }
        return owner?.matches(embedding(pcm)) == true
    }
    private val ring = FloatArray((SAMPLE_RATE * 2.5f).toInt())
    private var ringPos = 0
    private var ringFilled = 0
    @Volatile var ready = false
        private set
    @Volatile private var cmdHeard = false

    fun heardSpeech(): Boolean = cmdHeard

    private val urduEar = UrduEar.of(ctx)
    private val urduWorker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread({
        runCatching { android.os.Process.setThreadPriority(-8) }
        r.run()
    }, "skyla-urdu").apply { isDaemon = true } }
    private val said = ArrayList<FloatArray>()
    private var saidSize = 0
    private var early: java.util.concurrent.Future<String>? = null
    private var earlySize = 0

    @Volatile private var earlyId = 0
    private var earlyChecked = false

    private fun keepSaid(samples: FloatArray, spoken: Boolean) {
        if (saidSize > SAMPLE_RATE * 18) return
        said.add(samples)
        saidSize += samples.size
        while (!spoken && said.size > 1 && saidSize - said[0].size >= LEAD) {
            val gone = said.removeAt(0).size
            saidSize -= gone
            leadSize = (leadSize - gone).coerceAtLeast(0)
        }
    }

    private fun dropEarly() {
        earlyId++
        early = null
        earlyChecked = false
    }

    private fun saidSoFar(): FloatArray {
        val all = FloatArray(saidSize)
        var at = 0
        for (c in said) {
            c.copyInto(all, at)
            at += c.size
        }
        return all
    }

    private fun quickClip(): FloatArray {
        val all = saidSoFar()
        val skip = (leadSize - 4000).coerceIn(0, all.size)
        return if (skip == 0) all else all.copyOfRange(skip, all.size)
    }

    private fun startQuick(voiced: Int) {
        quickFor = voiced
        val clip = quickClip()
        if (clip.size > SAMPLE_RATE * 9 / 2) {
            quickJob = null
            return
        }
        val wake = commandFromWake
        quickJob = quickWorker.submit<String> {
            val t = quickEar.hear(clip).let { if (wake) CommandParser.stripWake(it) else it }
            val people: ((String) -> Float)? = if (Prefs.confirmCalls) ::score else null
            if (com.skyla.assistant.brain.Reflex.sure(t, { com.skyla.assistant.actions.AppIndex.ranked(ctx, it)?.second ?: 0f }, people) != null) t else ""
        }
    }

    private fun startEarly() {
        val clip = saidSoFar()
        earlySize = clip.size
        val id = ++earlyId
        earlyChecked = false
        early = urduWorker.submit<String> { if (id == earlyId) urduEar.hear(clip) else "" }
    }

    fun freeMemory() {
        if (phase != Phase.COMMAND) urduWorker.execute { urduEar.rest() }
    }

    private fun score(who: String) = com.skyla.assistant.actions.ContactFinder.best(ctx, who)?.score ?: 0f

    private fun earlyComplete(raw: String): Boolean {
        val job = early ?: return false
        if (earlyChecked || !job.isDone) return false
        earlyChecked = true
        val roman = runCatching { job.get() }.getOrNull().orEmpty()
        if (roman.isBlank()) return false
        val heard = if (commandFromWake) CommandParser.stripWake(roman) else roman
        val english = if (commandFromWake) CommandParser.stripWake(raw) else raw
        return CommandEndpoint.complete(com.skyla.assistant.brain.Hearing.choose(english, heard, false, ::score))
    }

    private fun urduFinal(): String = try {
        if (!urduEar.installed) {
            quickEar.prepare()
            quickEar.hear(saidSoFar())
        } else {
            if (early == null) startEarly()
            early?.get(4, java.util.concurrent.TimeUnit.SECONDS).orEmpty()
        }
    } catch (_: java.util.concurrent.TimeoutException) {
        SkylaLog.add("URDU", "took too long, used the main ear")
        ""
    } catch (t: Throwable) {
        SkylaLog.error("URDU", t)
        ""
    }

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
            start()
        }
    }

    fun stop() {
        running = false
        pause()
        thread?.join(2000)
        thread = null
    }

    @Synchronized fun listenForWake() {
        generation++
        resetKws = true
        phase = Phase.WAKE
    }

    @Synchronized fun listenForCommand(followUp: Boolean = false) {
        answering = followUp
        generation++
        pendingReplay = null
        commandFromWake = false
        newCommand = true
        phase = Phase.COMMAND
    }

    @Synchronized fun pause() {
        generation++
        phase = Phase.PAUSED
    }

    @Synchronized internal fun enroll() {
        generation++
        pendingReplay = null
        injected.clear()
        phase = Phase.ENROLL
    }

    private fun embedding(pcm: FloatArray): FloatArray? {
        val model = speaker ?: (com.skyla.assistant.core.Models.from(ctx, com.skyla.assistant.core.Models.LOCK) ?: return null).let { SpeakerEmbeddingExtractor(it.assets, it.at("models/speaker.onnx")) }.also { speaker = it }
        return model.embedding(pcm)
    }

    private fun captureSample(session: Int, pcm: FloatArray) {
        val step = VoiceEnrollment.state.value
        if (step == null || !step.recording) {
            advance(session, Phase.PAUSED)
            return
        }
        val detector = checkNotNull(vad)
        if (enrollmentSession != session) {
            detector.reset()
            detector.clear()
            enrollmentSession = session
            enrollmentFrames = 0
        }
        enrollmentFrames += pcm.size
        detector.acceptWaveform(pcm)
        if (!detector.empty()) {
            val clip = detector.front().samples
            detector.pop()
            try {
                val vector = if (clip.size in 5_600..96_000) embedding(clip) else null
                if (advance(session, Phase.PAUSED)) VoiceEnrollment.accept(step, vector)
            } finally {
                clip.fill(0f)
                detector.reset()
                detector.clear()
            }
        } else if (enrollmentFrames >= SAMPLE_RATE * 8 && advance(session, Phase.PAUSED)) {
            detector.reset()
            VoiceEnrollment.fail(step, "No clear phrase detected. Try again closer to the microphone.")
        }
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
        wakeList = WakeWords.list(s, Prefs.wakeName)
        kwsName = Prefs.wakeName
        kwsSensitivity = s
        resetKws = true
    }

    private fun buildAsr() {
        val from = com.skyla.assistant.core.Models.from(ctx, com.skyla.assistant.core.Models.ENGLISH)
        if (from == null) {
            SkylaLog.add("ENGINE", "no english ear on this phone yet, using the quick ear")
            return
        }
        val cfg = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = from.at("models/asr/encoder.onnx"),
                    decoder = from.at("models/asr/decoder.onnx"),
                    joiner = from.at("models/asr/joiner.onnx")
                ),
                tokens = from.at("models/asr/tokens.txt"),
                numThreads = 2,
                modelType = "zipformer2"
            ),
            enableEndpoint = false,
            decodingMethod = "greedy_search"
        )
        asr = OnlineRecognizer(from.assets, cfg)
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
    private fun openRecord(bluetooth: Boolean): AudioRecord? {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val preferred = if (bluetooth) ArmourAudio.input(ctx) else null
        // Prefer the same capture processing used for the enrolled voice on the phone.
        val sources = if (bluetooth) intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.MIC)
        else intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        for (source in sources) {
            var candidate: AudioRecord? = null
            try {
                val r = AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, SAMPLE_RATE * 4))
                candidate = r
                if (r.state == AudioRecord.STATE_INITIALIZED) {
                    if (preferred != null) runCatching { r.setPreferredDevice(preferred) }
                    r.startRecording()
                    if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        candidate = null
                        return r
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { candidate?.release() }
            }
        }
        return null
    }

    private val QUIET_RMS = 0.002

    private fun reallyCalled(spotter: KeywordSpotter, heard: FloatArray): Boolean {
        val a = asr ?: return true
        val began = android.os.SystemClock.elapsedRealtime()
        val strict = spotter.createStream(WakeCheck.STRICT)
        if (strict.ptr != 0L) try {
            strict.acceptWaveform(FloatArray(3200), SAMPLE_RATE)
            strict.acceptWaveform(heard.copyOfRange((heard.size - 28_800).coerceAtLeast(0), heard.size), SAMPLE_RATE)
            strict.acceptWaveform(FloatArray(6400), SAMPLE_RATE)
            while (spotter.isReady(strict)) {
                spotter.decode(strict)
                if (spotter.getResult(strict).keyword.isNotBlank()) return true
            }
        } finally {
            strict.release()
        }
        val s = a.createStream()
        val text = try {
            s.acceptWaveform(heard, SAMPLE_RATE)
            s.acceptWaveform(decoderTail, SAMPLE_RATE)
            while (a.isReady(s)) a.decode(s)
            a.getResult(s).text.trim()
        } finally {
            s.release()
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (WakeCheck.like(text)) {
            SkylaLog.add("WAKE", "checked in ${now - began} ms")
            return true
        }
        if (WakeCheck.repeated(refusedAt, now)) {
            refusedAt = 0L
            SkylaLog.add("WAKE", "called twice, answering")
            return true
        }
        refusedAt = now
        SkylaLog.add("WAKE", "ignored, that wasn't my name (${now - began} ms)")
        SkylaLog.words("sounded like", text)
        return false
    }


    private var quietMs = 0L
    private var gated = false
    private val preRoll = ArrayDeque<FloatArray>()

    private fun loop() {
        val t0 = android.os.SystemClock.elapsedRealtime()
        // Independent native models. Join before handing either model to the audio loop.
        val loadCommands = java.util.concurrent.FutureTask {
            buildAsr()
            ready = true
            SkylaLog.add("ENGINE", "ears ready in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            if (Prefs.romanUrdu && running) {
                quickWorker.execute { quickEar.prepare() }
                urduWorker.execute { urduEar.prepare() }
            }
            main.post { if (running) listener.onEarsReady() }
        }
        try {
            buildKws()
            buildVad()
            SkylaLog.add("ENGINE", "wake word ready in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            Thread(loadCommands, "skyla-load-asr").start()
        } catch (t: Throwable) {
            kwsStream?.release()
            kws?.release()
            vad?.release()
            asr?.release()
            SkylaLog.error("ENGINE", t)
            if (running) main.post { listener.onEngineError("Couldn't load my offline ears: ${t.message}") }
            running = false
            return
        }
        var rec: AudioRecord? = null
        var recordBluetooth = false
        val buf = ShortArray(SAMPLE_RATE / 10)
        var vadBuf = FloatArray(0)
        var lastText = ""
        var pause = 750L
        var failures = 0
        var cmdStart = 0L
        var lastSpeech = 0L
        var speechEnded = false
        var tailPadded = false
        var speechSeen = false
        var lastLevelPost = 0L
        var captureGeneration = -1
        var lastInput = -1
        var verificationReported = false
        var routeMisses = 0
        var ownerOnly = false
        var loudest = 0.0
        var peak = 0.0
        var hush = 0L
        var voiced = 0
        var vadSeen = false
        var wakeFrames = 0
        var wakeSound = 0
        var wakeSince = android.os.SystemClock.elapsedRealtime()
        var nice = 99
        while (running) {
            val session = generation
            val ph = synchronized(this) { phase }
            val wanted = if (ph == Phase.COMMAND || ph == Phase.WAKE) -8 else 0
            if (wanted != nice) {
                runCatching { android.os.Process.setThreadPriority(wanted) }
                nice = wanted
            }
            if (session != captureGeneration) {
                lastInput = -1
                verificationReported = false
                routeMisses = 0
                captureGeneration = session
                ownerOnly = Prefs.ownerVoiceEnabled
                val useBluetoothProfile = ph == Phase.COMMAND && ArmourAudio.output != null && Prefs.bluetoothVoiceEnabled
                if (!ownerOnly || bluetoothProfile != useBluetoothProfile ||
                    cachedVoice != (if (useBluetoothProfile) Prefs.sealedBluetoothVoice else Prefs.sealedVoice)) {
                    owner = null
                    cachedVoice = null
                    if (!ownerOnly && ph != Phase.ENROLL) {
                        speaker?.close()
                        speaker = null
                    }
                }
                bluetoothProfile = useBluetoothProfile
                if (ownerOnly || ph == Phase.ENROLL) injected.clear()
                speakerGate.reset()
                preRoll.clear()
                ringFilled = 0
                ringPos = 0
                quietMs = 0L
                gated = false
            }
            val watchSetup = ph == Phase.ENROLL && VoiceEnrollment.bluetooth
            val bluetooth = (ph == Phase.COMMAND && ArmourAudio.output != null) || watchSetup
            if (ph == Phase.PAUSED || ph == Phase.IDLE || (rec != null && recordBluetooth != bluetooth)) {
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
            val inj = if (ph == Phase.ENROLL || ownerOnly) null else injected.poll()
            if (inj != null) {
                Thread.sleep(100)
            }
            if (inj == null && rec == null) {
                recordBluetooth = bluetooth
                rec = openRecord(bluetooth)
                if (rec == null) {
                    failures++
                    if (failures == 10) {
                        SkylaLog.add("ENGINE", "microphone unavailable")
                        main.post { if (session == generation && running) listener.onEngineError("I can't reach the microphone right now.") }
                    }
                    Thread.sleep(500)
                    continue
                }
                failures = 0
            }
            val n = if (inj != null) inj.size else rec!!.read(buf, 0, if (ph == Phase.COMMAND) buf.size / 2 else buf.size)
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
            if (session != generation || !running) continue
            if ((com.skyla.assistant.BuildConfig.DEBUG || bluetooth || bluetoothProfile) && inj == null && n > 0) {
                val type = runCatching { rec?.routedDevice?.type }.getOrNull() ?: 0
                if (com.skyla.assistant.BuildConfig.DEBUG && lastInput != type) {
                    android.util.Log.i("SkylaArmour", "input_type=$type phase=$ph")
                    lastInput = type
                }
                if (bluetooth || bluetoothProfile) {
                    // Never train or check a Bluetooth identity against built-in mic frames.
                    if (type != ArmourAudio.output?.type) {
                        buf.fill(0)
                        if (++routeMisses >= 6 && advance(session, Phase.PAUSED)) {
                            if (watchSetup) VoiceEnrollment.state.value?.let {
                                VoiceEnrollment.fail(it, "Bluetooth mic disconnected. Please try again.")
                            } else main.post {
                                if (session == generation && running) listener.onEngineError("Bluetooth mic disconnected.")
                            }
                        }
                        continue
                    }
                    routeMisses = 0
                    if (watchSetup) VoiceEnrollment.state.value?.let { VoiceEnrollment.markReady(it) }
                }
            }
            val samples = inj ?: FloatArray(n) { buf[it] / 32768f }
            if (ph == Phase.ENROLL) {
                try {
                    captureSample(session, samples)
                } catch (t: Throwable) {
                    SkylaLog.error("ENROLL", t)
                    if (advance(session, Phase.PAUSED)) VoiceEnrollment.state.value?.let {
                        VoiceEnrollment.fail(it, "Voice setup failed. Check the microphone and try again.")
                    }
                } finally {
                    samples.fill(0f)
                    buf.fill(0)
                }
                continue
            }
            if (VoiceEnrollment.active || ownerOnly != Prefs.ownerVoiceEnabled) continue
            var acc = 0.0
            for (f in samples) acc += f * f
            try {
                if (ph == Phase.WAKE) {
                    pushRing(samples)
                    val rms = sqrt(acc / samples.size.coerceAtLeast(1))
                    noiseFloor = if (rms < noiseFloor) noiseFloor * 0.9 + rms * 0.1 else noiseFloor * 0.995 + rms * 0.005
                    wakeFrames++
                    if (rms > maxOf(0.01, noiseFloor * 4)) wakeSound++
                    if (android.os.SystemClock.elapsedRealtime() - wakeSince >= 600_000L) {
                        SkylaLog.add("WAKE", "listened ${wakeFrames * samples.size / SAMPLE_RATE} s of the last 10 min, ${wakeSound * samples.size / SAMPLE_RATE} s had sound")
                        wakeFrames = 0
                        wakeSound = 0
                        wakeSince = android.os.SystemClock.elapsedRealtime()
                    }
                    if (inj == null && rms < QUIET_RMS) quietMs += samples.size * 1000L / SAMPLE_RATE else quietMs = 0
                    if (quietMs >= 1500) {
                        if (!gated) gated = true
                        preRoll.addLast(samples)
                        while (preRoll.size > 3) preRoll.removeFirst()
                        continue
                    }
                    if (Prefs.wakeSensitivity != kwsSensitivity || Prefs.wakeName != kwsName) buildKws()
                    val k = kws ?: continue
                    if (resetKws || kwsStream == null || gated) {
                        kwsStream?.release()
                        kwsStream = k.createStream(wakeList).let { if (it.ptr != 0L) it else k.createStream() }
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
                            val history = snapshotRing()
                            // Limit the identity decision and ASR replay to the recent keyword.
                            val wake = if (ownerOnly) history.copyOfRange(
                                (history.size - 19_200).coerceAtLeast(0), history.size
                            ) else history
                            if (ownerOnly && !matchesOwner(wake)) {
                                resetKws = true
                                ringFilled = 0
                                break
                            }
                            if (!ownerOnly && Prefs.wakeDoubleCheck && !r.keyword.startsWith("JAAN") && !reallyCalled(k, history)) {
                                resetKws = true
                                break
                            }
                            if (session != generation || VoiceEnrollment.active) break
                            pendingReplay = wake
                            commandFromWake = true
                            answering = false
                            lastLoud = System.currentTimeMillis()
                            newCommand = true
                            if (!advance(session, Phase.COMMAND)) break
                            val kw = r.keyword
                            main.post { if (session == generation && running) listener.onWake(kw) }
                            break
                        }
                    }
                } else if (ph == Phase.COMMAND) {
                    val crms = sqrt(acc / samples.size.coerceAtLeast(1))
                    if (asr == null && !loadCommands.isDone) {
                        try {
                            loadCommands.get()
                        } catch (t: Throwable) {
                            SkylaLog.error("ENGINE", t)
                            if (advance(session, Phase.PAUSED)) main.post { if (session == generation && running) listener.onEngineError("Couldn't load my offline ears.") }
                            continue
                        }
                    }
                    val a = asr
                    val v = vad ?: continue
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (newCommand || a != null && asrStream == null) {
                        newCommand = false
                        asrStream?.release()
                        asrStream = a?.createStream()
                        v.reset()
                        v.clear()
                        speakerGate.reset()
                        vadBuf = FloatArray(0)
                        lastText = ""
                        pause = Prefs.endPauseMs.toLong()
                        speechSeen = false
                        speechEnded = false
                        tailPadded = false
                        cmdHeard = false
                        cmdStart = now
                        lastSpeech = now
                        lastVoice = now
                        said.clear()
                        saidSize = 0
                        leadSize = 0
                        dropEarly()
                        quickJob = null
                        quickFor = 0
                        hush = 0L
                        voiced = 0
                        vadSeen = false
                        loudest = 0.0
                        peak = 0.0
                        if (Prefs.romanUrdu) {
                            quickWorker.execute { quickEar.prepare() }
                            urduWorker.execute { urduEar.wakeUp() }
                        }
                        pendingReplay?.let { rep ->
                            if (rep.isNotEmpty()) {
                                asrStream?.acceptWaveform(rep, SAMPLE_RATE)
                                keepSaid(rep.copyOfRange((rep.size - LEAD).coerceAtLeast(0), rep.size), true)
                                leadSize = saidSize
                            }
                        }
                        pendingReplay = null
                    }
                    if (now - lastLevelPost > 60) {
                        SkylaState.level((sqrt(acc / n).toFloat() * 6f).coerceIn(0f, 1f))
                        lastLevelPost = now
                    }
                    val merged = vadBuf + samples
                    var off = 0
                    var speaking = false
                    while (merged.size - off >= 512) {
                        v.acceptWaveform(merged.copyOfRange(off, off + 512))
                        if (v.isSpeechDetected()) speaking = true
                        off += 512
                    }
                    vadBuf = merged.copyOfRange(off, merged.size)
                    val ended = !v.empty()
                    while (!v.empty()) v.pop()

                    var acceptedSpeech = !ownerOnly && (speaking || ended)
                    val input = if (!ownerOnly) samples else {
                        when (val result = speakerGate.offer(samples, speaking, ended)) {
                            SpeakerGate.Result.Quiet -> FloatArray(n)
                            SpeakerGate.Result.Pending -> {
                                if (now - cmdStart < 20_000L) continue
                                // Never execute an incomplete prefix on the hard limit.
                                if (advance(session, Phase.PAUSED)) main.post {
                                    if (session == generation && running) listener.onFinal("", false)
                                }
                                continue
                            }
                            SpeakerGate.Result.Rejected -> {
                                if (com.skyla.assistant.BuildConfig.DEBUG && !verificationReported) {
                                    android.util.Log.i("SkylaArmour", "owner_check_unmatched")
                                    verificationReported = true
                                }
                                // An interruption cannot cancel, replace or approve this turn.
                                if (now - cmdStart < 20_000L) {
                                    lastSpeech = now
                                    lastVoice = now
                                    continue
                                }
                                FloatArray(n)
                            }
                            is SpeakerGate.Result.Accepted -> {
                                if (com.skyla.assistant.BuildConfig.DEBUG && !speechSeen) {
                                    android.util.Log.i("SkylaArmour", "owner_check_passed")
                                }
                                acceptedSpeech = true
                                result.samples
                            }
                        }
                    }
                    if (session != generation || VoiceEnrollment.active) continue
                    peak = maxOf(peak, crms)
                    if (acceptedSpeech) loudest = maxOf(loudest, crms)
                    if (acceptedSpeech || (!ownerOnly && crms > maxOf(0.006, noiseFloor * 4.0, loudest * 0.2))) {
                        lastLoud = System.currentTimeMillis()
                        lastVoice = now
                    }
                    if (acceptedSpeech) vadSeen = true
                    if (crms < maxOf(0.006, noiseFloor * 3.0, loudest * 0.16)) hush += n * 1000L / SAMPLE_RATE else {
                        hush = 0L
                        voiced = saidSize + input.size
                    }
                    if (acceptedSpeech) {
                        speechSeen = true
                        cmdHeard = true
                        lastSpeech = now
                        speechEnded = ended
                        tailPadded = false
                    }
                    val s = asrStream
                    s?.acceptWaveform(input, SAMPLE_RATE)
                    if (Prefs.romanUrdu) {
                        keepSaid(input, vadSeen || commandFromWake && now - cmdStart < 900L)
                        if (acceptedSpeech && !ended) dropEarly()
                        else if (early == null && speechEnded) startEarly()
                    }
                    if (Prefs.romanUrdu && quickEar.ready && vadSeen && !answering && !ownerOnly && voiced > quickFor && (hush >= 100L || ended)) startQuick(voiced)
                    val reflex = quickJob?.takeIf { it.isDone && voiced == quickFor && hush >= 100L }?.let { job -> runCatching { job.get() }.getOrNull() }.orEmpty()
                    // The bundled streaming encoder consumes 128 frames per step. After
                    // confirmed silence, expose its pending words without waiting to
                    // record a whole chunk of quiet. Real silence still controls dispatch.
                    if (reflex.isEmpty() && speechEnded && !tailPadded && !answering && now - lastVoice >= 150L) {
                        s?.acceptWaveform(decoderTail, SAMPLE_RATE)
                        tailPadded = true
                    }
                    while (reflex.isEmpty() && a != null && s != null && a.isReady(s)) a.decode(s)
                    val raw = if (a != null && s != null) a.getResult(s).text.trim() else ""
                    val shown = if (commandFromWake) CommandParser.stripWake(raw) else raw
                    if (raw != lastText) {
                        // Decoder chunks can finish long after the last syllable.
                        if (!speechSeen && shown.isNotBlank()) lastSpeech = now
                        lastText = raw
                        pause = CommandEndpoint.pauseMs(shown, Prefs.endPauseMs, answering)
                        main.post { if (session == generation && running) listener.onPartial(shown) }
                    }
                    if (shown.isNotBlank() && (vadSeen || !commandFromWake)) {
                        speechSeen = true
                        cmdHeard = true
                    }
                    val elapsed = now - cmdStart
                    val wait = if (commandFromWake) minOf(Prefs.listenWaitSec * 1000L, 7000L) else Prefs.listenWaitSec * 1000L
                    val wakeOnly = Prefs.wakeReply && commandFromWake && !speechSeen && elapsed >= 1200 && now - lastVoice >= 950 && shown.isBlank()
                    val settled = speechSeen && (CommandEndpoint.settled(
                        pause, now - lastSpeech, now - lastVoice, speechEnded, answering
                    ) || (!answering && speechEnded && now - lastSpeech >= 150L && earlyComplete(raw)))
                    val done = reflex.isNotEmpty() || wakeOnly || settled || (!speechSeen && (now - lastVoice >= wait || !ownerOnly && elapsed >= wait + 1500L)) || elapsed >= 20_000
                    if (done) {
                        if (!advance(session, Phase.PAUSED)) continue
                        lastVoiceAt = lastVoice
                        if (reflex.isNotEmpty()) {
                            val fromWake = commandFromWake
                            lastLoudness = (peak * 1000).toInt()
                            lastHadSpeech = true
                            lastEar = "quick ear"
                            said.clear()
                            saidSize = 0
                            dropEarly()
                            quickJob = null
                            asrStream?.release()
                            asrStream = null
                            main.post { if (session == generation && running) listener.onFinal(reflex, fromWake) }
                            SkylaLog.add("HEARD", "${elapsed} ms, speech, loudness $lastLoudness, quick ear took ${quickEar.lastMs} ms")
                            SkylaLog.words("quick ear", reflex)
                            continue
                        }
                        if (!tailPadded) s?.acceptWaveform(decoderTail, SAMPLE_RATE)
                        s?.inputFinished()
                        while (a != null && s != null && a.isReady(s)) a.decode(s)
                        val fin = if (a == null || s == null || elapsed >= 20_000 && !settled || commandFromWake && !speechSeen) "" else a.getResult(s).text.trim()
                        lastLoudness = (peak * 1000).toInt()
                        lastHadSpeech = speechSeen
                        val fromWake = commandFromWake
                        val dictating = answering
                        val quick = !dictating && com.skyla.assistant.brain.CommandEndpoint.plainEnglish(if (fromWake) CommandParser.stripWake(fin) else fin)
                        val asked = android.os.SystemClock.elapsedRealtime()
                        val urdu = if (!quick && Prefs.romanUrdu && speechSeen && (fin.isNotBlank() || elapsed < 20_000)) {
                            main.post { if (session == generation && running) SkylaState.set(com.skyla.assistant.core.Mode.THINKING) }
                            urduFinal()
                        } else ""
                        said.clear()
                        saidSize = 0
                        dropEarly()
                        val chosen = if (urdu.isBlank()) fin else com.skyla.assistant.brain.Hearing.choose(
                            if (fromWake) CommandParser.stripWake(fin) else fin, if (fromWake) CommandParser.stripWake(urdu) else urdu, dictating
                        ) { who -> score(who) }
                        SkylaLog.add("HEARD", "${elapsed} ms, ${if (speechSeen) "speech" else "no speech"}, loudness ${(peak * 1000).toInt()}, ${if (quick) "plain english" else "then waited ${android.os.SystemClock.elapsedRealtime() - asked} ms"}")
                        lastEar = if (urdu.isBlank() || chosen == fin) "english ear" else if (urduEar.installed) "urdu ear" else "quick ear, full"
                        SkylaLog.words("english ear", fin)
                        SkylaLog.words("urdu ear", urdu)
                        asrStream?.release()
                        asrStream = null
                        main.post { if (session == generation && running) listener.onFinal(chosen, fromWake) }
                    }
                }
            } catch (t: Throwable) {
                SkylaLog.error("ENGINE", t)
                resetKws = true
                newCommand = true
                if (ownerOnly && advance(session, Phase.PAUSED)) {
                    main.post {
                        if (session == generation && running) {
                            listener.onEngineError("Voice verification unavailable. Check Owner Voice in Settings.")
                        }
                    }
                }
            }
        }
        try {
            rec?.stop()
        } catch (_: Throwable) {
        }
        rec?.release()
        runCatching { loadCommands.get() }
        kwsStream?.release()
        asrStream?.release()
        kws?.release()
        asr?.release()
        vad?.release()
        speakerGate.reset()
        owner = null
        cachedVoice = null
        speaker?.close()
        speaker = null
        quickWorker.execute { quickEar.release() }
        quickWorker.shutdown()
        urduWorker.execute { urduEar.release() }
        urduWorker.shutdown()
        kwsStream = null
        asrStream = null
        kws = null
        asr = null
        vad = null
        ready = false
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val LEAD = SAMPLE_RATE * 4 / 5
        private val decoderTail = FloatArray(128 * SAMPLE_RATE / 100)
    }
}
