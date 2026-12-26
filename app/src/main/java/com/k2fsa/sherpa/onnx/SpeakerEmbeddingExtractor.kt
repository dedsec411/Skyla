package com.k2fsa.sherpa.onnx

import android.content.res.AssetManager
import androidx.annotation.Keep
import java.io.Closeable

/** Field names and types are part of the sherpa-onnx JNI contract. */
@Keep
internal class SpeakerEmbeddingExtractorConfig(val model: String) {
    val numThreads = 2
    val debug = false
    val provider = "cpu"
}

@Keep
internal class SpeakerEmbeddingExtractor(assets: AssetManager?, model: String) : Closeable {
    private var handle = SpeakerEmbeddingExtractorConfig(model).let { if (assets != null) newFromAsset(assets, it) else newFromFile(it) }.also { check(it != 0L) }

    // The audio worker owns this extractor. Each utterance gets a fresh native stream.
    fun embedding(pcm: FloatArray): FloatArray? {
        check(handle != 0L)
        if (pcm.size !in 4_800..96_000 || pcm.any { !it.isFinite() }) return null
        val stream = OnlineStream(createStream(handle).also { check(it != 0L) })
        return try {
            // A short VAD cut can lose the quiet margins present in live mic windows.
            // Restore context with silence only, never another speaker's audio.
            val input = if (pcm.size < 16_000) {
                val margin = minOf(1_600, (16_000 - pcm.size) / 2)
                pcm.copyInto(FloatArray(pcm.size + 2 * margin), destinationOffset = margin)
            } else pcm
            stream.acceptWaveform(input, 16_000)
            stream.inputFinished()
            if (isReady(handle, stream.ptr)) compute(handle, stream.ptr) else null
        } finally {
            stream.release()
        }
    }

    override fun close() {
        if (handle != 0L) delete(handle)
        handle = 0L
    }

    private external fun newFromAsset(assets: AssetManager, config: SpeakerEmbeddingExtractorConfig): Long
    private external fun newFromFile(config: SpeakerEmbeddingExtractorConfig): Long
    private external fun createStream(ptr: Long): Long
    private external fun isReady(ptr: Long, streamPtr: Long): Boolean
    private external fun compute(ptr: Long, streamPtr: Long): FloatArray
    private external fun delete(ptr: Long)

    companion object {
        init { System.loadLibrary("sherpa-onnx-jni") }
    }
}
