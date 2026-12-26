package com.skyla.assistant.ears

import android.app.ActivityManager
import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.skyla.assistant.brain.Devanagari
import com.skyla.assistant.core.SkylaLog

class UrduEar(private val context: Context) {
    private var recognizer: OfflineRecognizer? = null
    private var tried = false
    private var slow = 0
    private val tail = FloatArray(4000)

    val installed get() = com.skyla.assistant.core.Models.has(context, com.skyla.assistant.core.Models.URDU)

    @Synchronized fun prepare(): Boolean {
        if (recognizer != null) return true
        val from = com.skyla.assistant.core.Models.from(context, com.skyla.assistant.core.Models.URDU) ?: return false
        if (tried) return false
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        if (memory.lowMemory || memory.availMem in 1..NEEDED) {
            SkylaLog.add("URDU", "waiting for memory, ${memory.availMem / 1_000_000} MB free")
            return false
        }
        tried = true
        return try {
            val started = System.currentTimeMillis()
            Devanagari.load(context.assets.open("models/urdu_words.txt").bufferedReader().readText())
            recognizer = OfflineRecognizer(
                from.assets,
                OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = ListenEngine.SAMPLE_RATE, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        nemo = OfflineNemoEncDecCtcModelConfig(model = from.at("models/urdu/model.onnx")),
                        tokens = from.at("models/urdu/tokens.txt"),
                        numThreads = 4
                    )
                )
            )
            warmUp()
            SkylaLog.add("URDU", "ear ready in ${System.currentTimeMillis() - started} ms")
            true
        } catch (t: Throwable) {
            SkylaLog.error("URDU", t)
            false
        }
    }

    private var usedAt = 0L

    @Synchronized fun wakeUp() {
        if (!prepare()) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - usedAt < 90_000L) return
        usedAt = now
        runCatching { warmUp() }
    }

    @Synchronized fun hear(samples: FloatArray): String {
        val r = recognizer ?: return ""
        if (samples.size < 4800) return ""
        usedAt = android.os.SystemClock.elapsedRealtime()
        val started = System.currentTimeMillis()
        val stream = r.createStream()
        return try {
            stream.acceptWaveform(samples + tail, ListenEngine.SAMPLE_RATE)
            r.decode(stream)
            val roman = Devanagari.roman(r.getResult(stream).text)
            val took = System.currentTimeMillis() - started
            SkylaLog.add("URDU", "${samples.size * 1000L / ListenEngine.SAMPLE_RATE} ms of speech in $took ms")
            slow = if (took > TOO_SLOW) slow + 1 else 0
            roman
        } catch (t: Throwable) {
            SkylaLog.error("URDU", t)
            ""
        } finally {
            stream.release()
            if (slow >= 3) {
                SkylaLog.add("URDU", "too slow on this phone, using the main ear")
                drop()
            }
        }
    }

    private fun warmUp() {
        val r = recognizer ?: return
        val stream = r.createStream()
        try {
            stream.acceptWaveform(FloatArray(ListenEngine.SAMPLE_RATE), ListenEngine.SAMPLE_RATE)
            r.decode(stream)
        } finally {
            stream.release()
        }
    }

    @Synchronized fun prepareForNote(): Boolean {
        if (recognizer == null) tried = false
        return prepare()
    }

    @Synchronized fun note(samples: FloatArray): String {
        if (recognizer == null && !prepareForNote()) return ""
        val r = recognizer ?: return ""
        val stream = r.createStream()
        return try {
            stream.acceptWaveform(samples + tail, ListenEngine.SAMPLE_RATE)
            r.decode(stream)
            r.getResult(stream).text.trim()
        } catch (t: Throwable) {
            SkylaLog.error("URDU", t)
            ""
        } finally {
            stream.release()
        }
    }

    @Synchronized fun rest() {
        if (recognizer == null) return
        drop()
        tried = false
        SkylaLog.add("URDU", "resting to free memory")
    }

    private fun drop() {
        recognizer?.release()
        recognizer = null
    }

    @Synchronized fun release() {
        drop()
        tried = false
        slow = 0
    }

    companion object {
        @Volatile private var one: UrduEar? = null

        fun of(context: Context): UrduEar = one ?: synchronized(this) { one ?: UrduEar(context.applicationContext).also { one = it } }

        private const val NEEDED = 420_000_000L
        private const val TOO_SLOW = 4000L
    }
}
