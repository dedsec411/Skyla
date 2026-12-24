package com.skyla.assistant.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ears.GoogleStt
import com.skyla.assistant.service.SkylaService

class SkylaVoiceService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        SkylaLog.add("ASSIST", "Skyla is the digital assistant")
        android.os.Handler(mainLooper).postDelayed({
            if (!SkylaService.running && com.skyla.assistant.core.Prefs.setupDone && com.skyla.assistant.core.Prefs.wakeEnabled &&
                checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                SkylaLog.add("ASSIST", "starting the ears")
                SkylaService.send(this, SkylaService.ACTION_START)
            }
        }, 1200)
    }

    companion object {
        fun isDefault(ctx: Context): Boolean {
            val cr = ctx.contentResolver
            val a = Settings.Secure.getString(cr, "assistant") ?: ""
            val v = Settings.Secure.getString(cr, "voice_interaction_service") ?: ""
            return a.contains(ctx.packageName) || v.contains(ctx.packageName)
        }
    }
}

class SkylaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = SkylaSession(this)
}

class SkylaSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        SkylaLog.add("ASSIST", "assist gesture")
        SkylaService.send(context, SkylaService.ACTION_LISTEN, assistantEntry = true)
        hide()
    }
}

class SkylaRecognitionService : RecognitionService() {
    private var delegate: SpeechRecognizer? = null

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        val cb = listener ?: return
        val comp = GoogleStt.googleComponent(this)
        if (comp == null) {
            try {
                cb.error(SpeechRecognizer.ERROR_CLIENT)
            } catch (_: Throwable) {
            }
            return
        }
        delegate?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(this, comp)
        delegate = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = safe { cb.readyForSpeech(params ?: Bundle()) }
            override fun onBeginningOfSpeech() = safe { cb.beginningOfSpeech() }
            override fun onRmsChanged(rmsdB: Float) = safe { cb.rmsChanged(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) = safe { if (buffer != null) cb.bufferReceived(buffer) }
            override fun onEndOfSpeech() = safe { cb.endOfSpeech() }
            override fun onError(error: Int) = safe { cb.error(error) }
            override fun onResults(results: Bundle?) = safe { cb.results(results ?: Bundle()) }
            override fun onPartialResults(partialResults: Bundle?) = safe { cb.partialResults(partialResults ?: Bundle()) }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        try {
            sr.startListening(recognizerIntent ?: Intent())
        } catch (_: Throwable) {
            safe { cb.error(SpeechRecognizer.ERROR_CLIENT) }
        }
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (_: Throwable) {
        }
    }

    override fun onCancel(listener: Callback?) {
        try {
            delegate?.cancel()
        } catch (_: Throwable) {
        }
    }

    override fun onStopListening(listener: Callback?) {
        try {
            delegate?.stopListening()
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        try {
            delegate?.destroy()
        } catch (_: Throwable) {
        }
        delegate = null
        super.onDestroy()
    }
}
