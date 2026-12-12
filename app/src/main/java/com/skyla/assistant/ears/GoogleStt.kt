package com.skyla.assistant.ears

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import java.util.Locale

class GoogleStt(context: Context) {
    private val ctx = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session = 0

    companion object {
        fun googleComponent(ctx: Context): ComponentName? {
            val services = ctx.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .filter { it.serviceInfo.packageName != ctx.packageName }
            val preferred = listOf("com.google.android.googlequicksearchbox", "com.google.android.as", "com.google.android.tts")
            for (p in preferred) {
                val s = services.firstOrNull { it.serviceInfo.packageName == p }
                if (s != null) return ComponentName(s.serviceInfo.packageName, s.serviceInfo.name)
            }
            return null
        }
    }

    fun available(): Boolean = googleComponent(ctx) != null

    fun listen(onPartial: (String) -> Unit, onResult: (String?) -> Unit) {
        cancel()
        val mySession = ++session
        val deadline = System.currentTimeMillis() + Prefs.listenWaitSec * 1000L
        var lastPartial = ""
        var finished = false
        fun finish(v: String?) {
            if (finished || mySession != session) return
            finished = true
            cancel()
            onResult(v)
        }
        fun attempt() {
            if (finished || mySession != session) return
            val comp = googleComponent(ctx)
            val sr = try {
                if (comp != null) SpeechRecognizer.createSpeechRecognizer(ctx, comp) else SpeechRecognizer.createSpeechRecognizer(ctx)
            } catch (t: Throwable) {
                SkylaLog.error("STT", t)
                finish(null)
                return
            }
            recognizer?.destroy()
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    SkylaState.level(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    SkylaLog.add("STT", "google error $error, partial \"$lastPartial\"")
                    when {
                        lastPartial.isNotBlank() -> finish(lastPartial)
                        (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && System.currentTimeMillis() < deadline -> {
                            main.postDelayed({ attempt() }, 80)
                        }
                        error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> finish("")
                        else -> finish(null)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = list?.firstOrNull()?.takeIf { it.isNotBlank() } ?: lastPartial
                    if (best.isBlank() && System.currentTimeMillis() < deadline) {
                        main.postDelayed({ attempt() }, 80)
                    } else finish(best)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    list?.firstOrNull()?.let {
                        if (it.isNotBlank()) {
                            lastPartial = it
                            onPartial(it)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val lang = Locale.getDefault().let { if (it.language == "en" && it.country in setOf("US", "GB", "IN", "AU", "CA")) it.toLanguageTag() else "en-US" }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, Prefs.endPauseMs.toLong() + 500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, Prefs.endPauseMs.toLong() + 500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, Prefs.listenWaitSec * 1000L)
            }
            try {
                sr.startListening(intent)
            } catch (t: Throwable) {
                SkylaLog.error("STT", t)
                finish(if (lastPartial.isNotBlank()) lastPartial else null)
            }
        }
        attempt()
    }

    fun cancel() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    fun abort() {
        session++
        cancel()
    }
}
