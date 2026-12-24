package com.skyla.assistant.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.ArmourAudio
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sin

object UrduVoice {
    const val ENGINE = "com.google.android.tts"
    private val urdu = Locale("ur", "PK")
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var starting = false
    @Volatile private var google = false
    @Volatile private var bundled = false
    val own get() = Prefs.urduEngine != "google" && bundled
    val ready get() = own || google
    @Volatile private var latch: CountDownLatch? = null

    fun start(context: Context, then: (() -> Unit)? = null) {
        val app = context.applicationContext
        Thread({
            try {
                if (!UrduSay.loaded) UrduSay.load(
                    app.assets.open("say_ur.txt").bufferedReader().readText(),
                    app.assets.open("roman_urdu.tsv").bufferedReader().readText()
                )
                UrduSay.mood = Prefs.urduMood
                bundled = app.assets.list(SkylaVoice.URDU)?.contains("voice.onnx") == true
                UrduSay.speaksScript = ready && Prefs.replyLang != "english"
                if (own) main.post { then?.invoke() }
            } catch (t: Throwable) {
                SkylaLog.error("URDUVOICE", t)
            }
        }, "skyla-urdu-lines").start()
        if (Prefs.urduEngine == "google" || !hasOwn(app)) main.post {
            if (google || starting) {
                then?.invoke()
                return@post
            }
            starting = true
            tts?.shutdown()
            tts = TextToSpeech(app, { status ->
                starting = false
                if (status == TextToSpeech.SUCCESS) refresh() else SkylaLog.add("URDUVOICE", "Google speech is not available")
                then?.invoke()
            }, ENGINE)
        }
    }

    private fun hasOwn(app: Context) = runCatching { app.assets.list(SkylaVoice.URDU)?.contains("voice.onnx") == true }.getOrDefault(false)

    fun chooseEngine(context: Context, id: String, then: () -> Unit) {
        Prefs.urduEngine = id
        UrduSay.speaksScript = ready && Prefs.replyLang != "english"
        UrduSay.forget()
        start(context, then)
    }

    private fun installed(v: Voice) = v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true

    fun voices(): List<Voice> = runCatching {
        tts?.voices.orEmpty().filter { it.locale.language == "ur" && installed(it) && !it.isNetworkConnectionRequired }
            .sortedBy { (if (it.locale.country == "PK") "0" else "1") + it.name }
    }.getOrDefault(emptyList())

    fun refresh() {
        val t = tts ?: return
        val state = runCatching { t.setLanguage(urdu) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        val list = voices()
        google = state >= TextToSpeech.LANG_AVAILABLE && list.isNotEmpty()
        val chosen = list.firstOrNull { it.name == Prefs.urduVoice } ?: list.firstOrNull()
        if (google && chosen != null) runCatching { t.voice = chosen }
        UrduSay.speaksScript = ready && Prefs.replyLang != "english"
        SkylaLog.add("URDUVOICE", if (google) "ready, ${list.size} voices" else "Urdu voice is not on this phone yet")
    }

    fun installIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(ENGINE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun choose(name: String) {
        Prefs.urduVoice = name
        refresh()
    }

    fun chooseLanguage(lang: String) {
        Prefs.replyLang = lang
        UrduSay.speaksScript = ready && lang != "english"
        UrduSay.forget()
    }

    fun chooseMood(mood: String) {
        Prefs.urduMood = mood
        UrduSay.mood = mood
        UrduSay.forget()
    }

    fun wanted(): Boolean = ready && UrduSay.loaded && when (Prefs.replyLang) {
        "urdu" -> true
        "english" -> false
        else -> Prefs.lastUrdu
    }

    fun line(text: String): UrduSay.Line? = if (wanted()) UrduSay.line(text) else null

    fun show(text: String): String = line(text)?.roman ?: text

    fun stop() {
        runCatching { tts?.stop() }
        latch?.countDown()
    }

    fun speak(script: String, halted: () -> Boolean): Boolean {
        val t = tts ?: return false
        val done = CountDownLatch(1)
        latch = done
        var failed = false
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit

            override fun onDone(id: String?) = done.countDown()

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                failed = true
                done.countDown()
            }

            override fun onError(id: String?, code: Int) {
                failed = true
                done.countDown()
            }

            override fun onStop(id: String?, interrupted: Boolean) = done.countDown()
        })
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(if (ArmourAudio.output != null) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        )
        t.setSpeechRate(Prefs.voiceSpeed.coerceIn(0.7f, 1.6f))
        t.setPitch(Prefs.urduPitch.coerceIn(0.8f, 1.4f))
        if (t.speak(script.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, Bundle(), "skyla-ur") != TextToSpeech.SUCCESS) return false
        val began = System.currentTimeMillis()
        while (!done.await(60, TimeUnit.MILLISECONDS)) {
            val at = System.currentTimeMillis() - began
            if (halted() || at > 90_000L) {
                runCatching { t.stop() }
                break
            }
            SkylaState.level((0.25f + 0.35f * abs(sin(at / 170.0)).toFloat() * (0.6f + 0.4f * abs(sin(at / 61.0)).toFloat())))
        }
        return !failed || halted()
    }
}
