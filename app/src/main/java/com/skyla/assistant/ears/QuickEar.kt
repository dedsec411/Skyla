package com.skyla.assistant.ears

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.skyla.assistant.brain.Devanagari
import com.skyla.assistant.core.SkylaLog

class QuickEar(private val context: Context) {
    @Volatile private var recognizer: OfflineRecognizer? = null
    private var tried = false
    private val tail = FloatArray(3200)
    @Volatile var lastMs = 0L
        private set

    val ready get() = recognizer != null

    @Synchronized fun prepare() {
        if (recognizer != null || tried) return
        tried = true
        try {
            if (context.assets.list("models/quick")?.contains("model.onnx") != true) return
            Devanagari.load(context.assets.open("models/urdu_words.txt").bufferedReader().readText())
            val r = OfflineRecognizer(
                context.assets,
                OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = ListenEngine.SAMPLE_RATE, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        nemo = OfflineNemoEncDecCtcModelConfig(model = "models/quick/model.onnx"),
                        tokens = "models/urdu/tokens.txt",
                        numThreads = 2
                    )
                )
            )
            recognizer = r
            hear(FloatArray(ListenEngine.SAMPLE_RATE))
            SkylaLog.add("QUICK", "quick ear ready, $lastMs ms a second of sound")
        } catch (t: Throwable) {
            SkylaLog.error("QUICK", t)
        }
    }

    @Synchronized fun hear(samples: FloatArray): String {
        val r = recognizer ?: return ""
        if (samples.size < 4000) return ""
        val began = android.os.SystemClock.elapsedRealtime()
        val s = r.createStream()
        return try {
            s.acceptWaveform(samples + tail, ListenEngine.SAMPLE_RATE)
            r.decode(s)
            Devanagari.roman(r.getResult(s).text)
        } catch (t: Throwable) {
            SkylaLog.error("QUICK", t)
            ""
        } finally {
            s.release()
            lastMs = android.os.SystemClock.elapsedRealtime() - began
        }
    }

    @Synchronized fun release() {
        recognizer?.release()
        recognizer = null
        tried = false
    }
}
