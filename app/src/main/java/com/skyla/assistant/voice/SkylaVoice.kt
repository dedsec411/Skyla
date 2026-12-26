package com.skyla.assistant.voice

import com.skyla.assistant.core.ArmourAudio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaState
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

object SkylaVoice {
    const val URDU = "models/urdu_voice"
    private var urdu: OfflineTts? = null
    private var urduFailed = false

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "skyla-voice").apply { priority = Thread.MAX_PRIORITY - 1 } }
    private val main = Handler(Looper.getMainLooper())
    private var tts: OfflineTts? = null
    private var loadedId: String? = null
    private var androidTts: TextToSpeech? = null
    @Volatile private var androidReady = false
    @Volatile private var stopFlag = false
    @Volatile private var gen = 0
    private val ttsThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
    @Volatile private var activeGen = 0

    private fun halted() = stopFlag || activeGen != gen
    @Volatile private var track: AudioTrack? = null
    @Volatile var speaking = false
        private set
    @Volatile var lastSpoken: String = ""
        private set
    @Volatile private var urgent = 0
    @Volatile private var speakCalledAt = 0L
    private val cache = object : LinkedHashMap<String, ShortArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>?): Boolean = size > 90
    }
    private const val URDU_ID = "urdu5"

    private fun englishId() = "${Prefs.voiceId}@${"%.2f".format(Locale.US, Prefs.voiceSpeed)}"
    private fun urduId() = "$URDU_ID@${"%.2f".format(Locale.US, Prefs.voiceSpeed)}"

    private fun cached(voice: String, text: String): ShortArray? {
        synchronized(cache) { cache["$voice|$text"] }?.let { return it }
        val found = ReadyVoice.read(voice, text) ?: return null
        synchronized(cache) { cache["$voice|$text"] = found }
        return found
    }

    private fun store(voice: String, text: String, pcm: ShortArray) {
        synchronized(cache) { cache["$voice|$text"] = pcm }
        ReadyVoice.write(voice, text, pcm)
    }

    private fun known(voice: String, text: String) = synchronized(cache) { cache.containsKey("$voice|$text") } || ReadyVoice.has(voice, text)

    fun hasReady(text: String): Boolean {
        val line = UrduVoice.line(text)
        return if (line != null) UrduVoice.own && known(urduId(), cleanForSpeech(com.skyla.assistant.brain.UrduSay.sound(line.script)))
        else known(englishId(), cleanForSpeech(text))
    }

    @Volatile private var filling = false

    fun fillReady(context: Context) {
        if (filling) return
        filling = true
        val app = context.applicationContext
        Thread({
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                val say = com.skyla.assistant.brain.UrduSay
                val apps = com.skyla.assistant.actions.AppIndex.popular(app).map { "Opening $it!" }
                val urduLines = if (Prefs.replyLang != "english" && UrduVoice.own) (say.readyScripts() + apps.mapNotNull { say.line(it)?.script }).map { cleanForSpeech(say.sound(it)) } else emptyList()
                val englishLines = if (Prefs.replyLang != "urdu") (com.skyla.assistant.brain.Persona.instant + say.readyEnglish() + apps).map { cleanForSpeech(it) } else emptyList()
                val work = urduLines.map { true to it } + englishLines.map { false to it }
                var made = 0
                for ((urduLine, text) in (if (Prefs.lastUrdu || Prefs.replyLang == "urdu") work else work.sortedBy { it.first }).distinct()) {
                    val voice = if (urduLine) urduId() else englishId()
                    if (text.length !in 2..140 || ReadyVoice.has(voice, text)) continue
                    while (speaking || urgent > 0 || SkylaState.status.value.mode !in setOf(com.skyla.assistant.core.Mode.WAKE, com.skyla.assistant.core.Mode.SLEEPING) || com.skyla.assistant.core.Saver.active) Thread.sleep(3000)
                    val began = System.currentTimeMillis()
                    exec.submit {
                        if (urgent > 0) return@submit
                        val before = android.os.Process.getThreadPriority(android.os.Process.myTid())
                        try {
                            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                            val engine = if (urduLine) urduEngine(app) else if (ensureLoaded(app)) tts else null
                            if (engine != null) make(voice, text, engine)
                        } catch (_: Throwable) {
                        } finally {
                            runCatching { android.os.Process.setThreadPriority(before) }
                        }
                    }.get()
                    made++
                    Thread.sleep((System.currentTimeMillis() - began).coerceIn(300, 4000))
                }
                if (made > 0) com.skyla.assistant.core.SkylaLog.add("VOICE", "$made lines ready to play instantly")
            } catch (_: Throwable) {
            } finally {
                filling = false
            }
        }, "skyla-fill-voice").start()
    }

    private fun make(voice: String, text: String, engine: OfflineTts) {
        val speed = Prefs.voiceSpeed.coerceIn(0.7f, 1.6f)
        val parts = splitSentences(text).map { s -> cached(voice, s) ?: toPcm(engine.generate(s, 0, speed).samples, engine.sampleRate()).also { store(voice, s, it) } }
        if (parts.size > 1) store(voice, text, join(parts))
    }

    private fun join(parts: List<ShortArray>): ShortArray {
        val all = ShortArray(parts.sumOf { it.size })
        var at = 0
        for (p in parts) {
            p.copyInto(all, at)
            at += p.size
        }
        return all
    }

    private fun toPcm(samples: FloatArray, sr: Int): ShortArray {
        val pcm = ShortArray(samples.size + sr / 12)
        val g = evenGain(samples)
        for (k in samples.indices) pcm[k] = ((samples[k] * g).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        return pcm
    }

    fun warmUp(context: Context) {
        val app = context.applicationContext
        ReadyVoice.open(app)
        UrduVoice.start(app)
        exec.execute {
            if (Prefs.replyLang != "urdu") ensureLoaded(app)
            if (Prefs.urduEngine != "google" && Prefs.replyLang != "english" && (Prefs.replyLang == "urdu" || Prefs.lastUrdu)) urduEngine(app)
        }
        main.post { ensureAndroidTts(app) }
    }

    fun reload(context: Context) {
        val app = context.applicationContext
        exec.execute {
            tts?.release()
            tts = null
            loadedId = null
            ensureLoaded(app)
        }
    }

    private fun urduEngine(context: Context): OfflineTts? {
        urdu?.let { return it }
        if (urduFailed) return null
        return try {
            OfflineTts(context.assets, OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(model = "$URDU/voice.onnx", tokens = "$URDU/tokens.txt", dataDir = espeakDir(context), noiseScale = 0.4f, noiseScaleW = 0.7f, lengthScale = 1.05f),
                    numThreads = ttsThreads
                ),
                maxNumSentences = 1
            )).also { urdu = it }
        } catch (t: Throwable) {
            urduFailed = true
            com.skyla.assistant.core.SkylaLog.error("URDUVOICE", t)
            null
        }
    }

    private fun speakScript(context: Context, script: String): Boolean {
        if (UrduVoice.own) {
            val text = cleanForSpeech(com.skyla.assistant.brain.UrduSay.sound(script))
            val engine = if (urdu == null && known(urduId(), text)) null else urduEngine(context)
            if (engine != null || known(urduId(), text)) if (speakNeural(text, engine, 1f, urduId())) return true
        }
        var ok = true
        for (piece in script.split(" ").chunked(120) { it.joinToString(" ") }) if (!halted()) ok = UrduVoice.speak(cleanForSpeech(piece), ::halted) && ok
        return ok
    }

    fun rest() {
        exec.execute {
            if (speaking) return@execute
            if (UrduVoice.wanted()) {
                tts?.release()
                tts = null
                loadedId = null
            } else {
                urdu?.release()
                urdu = null
            }
        }
    }

    fun record(context: Context, script: String, done: (ShortArray?, Int) -> Unit) {
        val app = context.applicationContext
        exec.execute {
            val e = urduEngine(app)
            val pcm = e?.let { x ->
                runCatching {
                    val parts = splitSentences(cleanForSpeech(com.skyla.assistant.brain.UrduSay.sound(script)), false).map { toPcm(x.generate(it, 0, Prefs.voiceSpeed.coerceIn(0.7f, 1.6f)).samples, x.sampleRate()) }
                    val all = ShortArray(parts.sumOf { it.size })
                    var at = 0
                    for (p in parts) {
                        p.copyInto(all, at)
                        at += p.size
                    }
                    all
                }.getOrNull()
            }
            main.post { done(pcm, e?.sampleRate() ?: 22050) }
        }
    }

    fun speakUrdu(context: Context, script: String) {
        val app = context.applicationContext
        speakCalledAt = System.currentTimeMillis()
        gen++
        stop()
        val myGen = gen
        exec.execute {
            if (myGen != gen) return@execute
            activeGen = myGen
            stopFlag = false
            speaking = true
            val focus = requestFocus(app)
            speakScript(app, script)
            abandonFocus(app, focus)
            SkylaState.level(0f)
            speaking = false
        }
    }

    fun speak(context: Context, text: String, onDone: (() -> Unit)? = null) {
        val app = context.applicationContext
        val clean = cleanForSpeech(text)
        val myGen = gen
        urgent++
        speakCalledAt = System.currentTimeMillis()
        exec.execute {
            urgent = (urgent - 1).coerceAtLeast(0)
            if (myGen != gen) {
                com.skyla.assistant.core.SkylaLog.add("VOICE", "skipped an older reply")
                onDone?.let { main.post(it) }
                return@execute
            }
            activeGen = myGen
            stopFlag = false
            if (clean.isBlank()) {
                onDone?.let { main.post(it) }
                return@execute
            }
            speaking = true
            lastSpoken = text
            val focus = requestFocus(app)
            var ok = false
            try {
                UrduVoice.line(text)?.let {
                    if (!UrduVoice.own) com.skyla.assistant.core.SkylaLog.add("TIMING", "urdu voice started after ${System.currentTimeMillis() - speakCalledAt} ms")
                    ok = speakScript(app, it.script)
                }
                if (!ok && !halted()) {
                    val quick = Prefs.voiceId == Prefs.VOICE_BUILTIN && known(englishId(), clean)
                    if (quick || ensureLoaded(app)) ok = speakNeural(clean, tts, Prefs.voicePitch.coerceIn(0.8f, 1.4f), englishId())
                }
            } catch (_: Throwable) {
                ok = false
            }
            if (!ok && !halted()) {
                com.skyla.assistant.core.SkylaLog.add("VOICE", "neural voice unavailable, using system voice")
                speakAndroid(app, clean)
            }
            abandonFocus(app, focus)
            SkylaState.level(0f)
            speaking = false
            onDone?.let { main.post(it) }
        }
    }

    fun interrupt() {
        gen++
        stop()
    }

    fun stop() {
        stopFlag = true
        try {
            track?.pause()
            track?.flush()
        } catch (_: Throwable) {
        }
        UrduVoice.stop()
        try {
            androidTts?.stop()
        } catch (_: Throwable) {
        }
    }

    private fun espeakDir(context: Context): String {
        val target = File(context.filesDir, "espeak-ng-data")
        val marker = File(target, ".skyla_v2")
        if (!marker.exists()) {
            copyAssetDir(context, "models/espeak-ng-data", target)
            marker.writeText("ok")
        }
        return target.absolutePath
    }

    private fun copyAssetDir(context: Context, assetPath: String, dest: File) {
        val list = context.assets.list(assetPath) ?: emptyArray()
        if (list.isEmpty()) {
            dest.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input -> FileOutputStream(dest).use { input.copyTo(it) } }
            return
        }
        dest.mkdirs()
        for (name in list) copyAssetDir(context, "$assetPath/$name", File(dest, name))
    }

    private fun ensureLoaded(context: Context): Boolean {
        var id = Prefs.voiceId
        if (tts != null && loadedId == id) return true
        tts?.release()
        tts = null
        loadedId = null
        return try {
            val data = espeakDir(context)
            val v = VoiceCatalog.voices.firstOrNull { it.id == id }
            if (v == null || !VoiceCatalog.isReady(context, v)) {
                id = Prefs.VOICE_BUILTIN
                Prefs.voiceId = id
            }
            val engine = if (id == Prefs.VOICE_BUILTIN) {
                val from = com.skyla.assistant.core.Models.from(context, com.skyla.assistant.core.Models.VOICE) ?: return false
                val cfg = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = from.at("models/voice/voice.onnx"),
                            tokens = from.at("models/voice/tokens.txt"),
                            dataDir = data
                        ),
                        numThreads = ttsThreads
                    ),
                    maxNumSentences = 1
                )
                OfflineTts(from.assets, cfg)
            } else {
                val cfg = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = VoiceCatalog.modelFile(context, id).absolutePath,
                            tokens = VoiceCatalog.tokensFile(context, id).absolutePath,
                            dataDir = data
                        ),
                        numThreads = ttsThreads
                    ),
                    maxNumSentences = 1
                )
                OfflineTts(null, cfg)
            }
            tts = engine
            loadedId = id
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun splitSentences(text: String, quickStart: Boolean = true): List<String> {
        val parts = text.split(Regex("(?<=[.!?;:۔؟])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        val first = if (quickStart) parts.firstOrNull() else null
        if (first != null && first.length > 40) {
            val comma = first.indexOfAny(charArrayOf(',', '،'), 10)
            if (comma in 10..70 && first.length - comma > 12) {
                val head = first.substring(0, comma + 1).trim()
                val tail = first.substring(comma + 1).trim()
                return listOf(head) + splitSentences(listOf(tail).plus(parts.drop(1)).joinToString(" "), false)
            }
        }
        for (p in parts) {
            if (p.length <= 220) out.add(p) else {
                var rest = p
                while (rest.length > 220) {
                    val cut = maxOf(rest.lastIndexOf(',', 200), rest.lastIndexOf('،', 200)).takeIf { it > 60 } ?: rest.lastIndexOf(' ', 200).takeIf { it > 60 } ?: 200
                    out.add(rest.substring(0, cut + 1).trim())
                    rest = rest.substring(cut + 1).trim()
                }
                if (rest.isNotEmpty()) out.add(rest)
            }
        }
        return out
    }

    private fun speakNeural(text: String, from: OfflineTts?, pitch: Float, voice: String): Boolean {
        val ready = cached(voice, text)
        if (from == null && ready == null) return false
        val sr = from?.sampleRate() ?: 22050
        val device = ArmourAudio.output
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val at = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (device != null) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sr)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = at
        if (device != null) runCatching { at.setPreferredDevice(device) }
        try {
            at.playbackParams = PlaybackParams().setPitch(pitch).setSpeed(1.0f)
        } catch (_: Throwable) {
        }
        val queue = LinkedBlockingQueue<ShortArray>()
        val end = ShortArray(0)
        var written = 0L
        val wasCached = ready != null
        val player = Thread({
            try {
                at.play()
                var lastOutput = -1
                val block = 1024
                var first = true
                while (true) {
                    val pcm = queue.take()
                    if (pcm === end || halted()) break
                    if (first) {
                        first = false
                        com.skyla.assistant.core.SkylaLog.add("TIMING", "voice started after ${System.currentTimeMillis() - speakCalledAt} ms${if (wasCached) " (instant cache)" else ""}")
                    }
                    var i = 0
                    while (i < pcm.size && !halted()) {
                        val e = minOf(i + block, pcm.size)
                        var acc = 0.0
                        for (k in i until e) {
                            val v = pcm[k] / 32768.0
                            acc += v * v
                        }
                        SkylaState.level((sqrt(acc / (e - i)).toFloat() * 4f).coerceIn(0f, 1f))
                        at.write(pcm, i, e - i)
                        if (com.skyla.assistant.BuildConfig.DEBUG) {
                            val type = runCatching { at.routedDevice?.type }.getOrNull() ?: 0
                            if (lastOutput != type) {
                                android.util.Log.i("SkylaArmour", "output_type=$type")
                                lastOutput = type
                            }
                        }
                        written += (e - i)
                        i = e
                    }
                }
            } catch (_: Throwable) {
            }
        }, "skyla-player")
        player.start()
        val speed = Prefs.voiceSpeed.coerceIn(0.7f, 1.6f)
        var produced = false
        try {
            if (ready != null) {
                queue.put(ready)
                produced = true
            } else {
                val parts = mutableListOf<ShortArray>()
                for (sentence in splitSentences(text)) {
                    if (halted()) break
                    val pcm = cached(voice, sentence) ?: toPcm((from ?: break).generate(sentence, 0, speed).samples, sr)
                    queue.put(pcm)
                    if (sentence.length <= 90) store(voice, sentence, pcm)
                    parts.add(pcm)
                    produced = true
                }
                if (!halted() && text.length <= 90 && parts.size > 1) store(voice, text, join(parts))
            }
        } finally {
            queue.put(end)
        }
        player.join(60_000)
        if (!halted()) {
            val deadline = System.currentTimeMillis() + 2500L
            while (!halted() && at.playbackHeadPosition < written - 64 && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
        }
        try {
            at.stop()
            at.release()
        } catch (_: Throwable) {
        }
        track = null
        return produced || halted()
    }

    private fun ensureAndroidTts(context: Context) {
        if (androidTts != null) return
        androidTts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val t = androidTts ?: return@TextToSpeech
                t.language = Locale.US
                val female = t.voices?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                    ?.firstOrNull { it.name.contains("female", true) || it.name.contains("tpf") || it.name.contains("sfg") || it.name.contains("iob") }
                if (female != null) t.voice = female
                t.setPitch(1.15f)
                t.setSpeechRate(1.05f)
                androidReady = true
            }
        }
    }

    private fun speakAndroid(context: Context, text: String) {
        main.post { ensureAndroidTts(context) }
        var waited = 0
        while (!androidReady && waited < 3000) {
            Thread.sleep(50)
            waited += 50
        }
        val t = androidTts ?: return
        if (!androidReady) return
        val latch = CountDownLatch(1)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                SkylaState.level(0.5f)
            }

            override fun onDone(utteranceId: String?) {
                latch.countDown()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                latch.countDown()
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                latch.countDown()
            }
        })
        val params = Bundle()
        t.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(voiceUsage()).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        t.speak(text, TextToSpeech.QUEUE_FLUSH, params, "skyla")
        latch.await(30, TimeUnit.SECONDS)
    }

    private var focusRequest: AudioFocusRequest? = null

    private fun voiceUsage() = if (ArmourAudio.output != null) AudioAttributes.USAGE_VOICE_COMMUNICATION
        else AudioAttributes.USAGE_ASSISTANT

    private fun requestFocus(context: Context): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(voiceUsage())
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
        focusRequest = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus(context: Context, had: Boolean) {
        if (!had) return
        val am = context.getSystemService(AudioManager::class.java) ?: return
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
    }

    fun cleanForSpeech(text: String): String {
        var t = text
        t = t.replace(Regex("https?://\\S+"), "")
        t = t.replace(Regex("[*_#`~>|\\[\\]{}]"), "")
        t = t.replace("&", " and ")
        t = t.replace(Regex("[\\p{So}\\p{Cn}\\x{1F000}-\\x{1FFFF}]"), "")
        t = t.replace(Regex("\\s+"), " ")
        return t.trim()
    }
}
