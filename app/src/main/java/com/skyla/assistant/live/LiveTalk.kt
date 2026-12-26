package com.skyla.assistant.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import androidx.core.content.ContextCompat
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.UnlockGate
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

class LiveTalk(private val ctx: Context, private val about: String, private val listener: Listener, private val address: String = LiveWire.SOCKET, private val testMic: Boolean = false) {
    interface Listener {
        fun onLiveReady()
        fun onLiveUser(text: String)
        fun onLiveSkyla(text: String)
        fun onLiveSpeaking(on: Boolean)
        fun onLiveCall(call: LiveWire.Call, answer: (String) -> Unit)
        fun onLiveEnd(why: String, trouble: Boolean)
    }

    private val main = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build()
    private val waiting = ArrayDeque<String>()
    private val play = LinkedBlockingQueue<ByteArray>()
    private val order = (listOf(Prefs.liveModel) + LiveWire.models).filter { it.isNotBlank() }.distinct()
    private var at = 0
    @Volatile private var socket: WebSocket? = null
    @Volatile private var ready = false
    @Volatile private var over = false
    @Volatile private var flush = false
    @Volatile private var playingUntil = 0L
    @Volatile private var lastActive = SystemClock.elapsedRealtime()
    @Volatile private var userDoneAt = 0L
    private val began = SystemClock.elapsedRealtime()
    private var key = ""

    val playing get() = SystemClock.elapsedRealtime() < playingUntil

    fun start(apiKey: String) {
        key = apiKey
        connect()
        if (!testMic) Thread({ listen() }, "skyla-live-mic").start()
        Thread({ speak() }, "skyla-live-voice").start()
        main.postDelayed(watch, 1000)
    }

    fun stop() = finish("stopped", false)

    fun say(json: String) {
        if (ready) socket?.send(json)
    }

    private fun connect() {
        val model = order[at]
        val url = address + (if ("?" in address) "&" else "?") + "key=" + Net.enc(key)
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(LiveWire.setup(model, Prefs.liveVoice, about))
            }

            override fun onMessage(webSocket: WebSocket, text: String) = hear(webSocket, text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = hear(webSocket, bytes.utf8())

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                gone(webSocket, code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                gone(webSocket, response?.code ?: 0, t.javaClass.simpleName)
            }
        })
    }

    private fun gone(ws: WebSocket, code: Int, why: String) {
        if (over || ws !== socket) return
        SkylaLog.add("LIVE", "${order[at]} closed with $code ${why.take(140)}")
        val refused = !ready && code !in setOf(0, 401, 403)
        if (refused && at + 1 < order.size) {
            at++
            connect()
            return
        }
        finish(
            when {
                code == 401 || code == 403 || why.contains("API key", true) -> "Google didn't accept the key."
                why.contains("quota", true) || code == 429 -> "The free Google limit is used up for now."
                code == 0 -> "I lost the internet connection."
                else -> "Google closed the live talk."
            }, true
        )
    }

    private fun hear(ws: WebSocket, text: String) {
        if (over || ws !== socket) return
        val n = try {
            LiveWire.read(text)
        } catch (t: Throwable) {
            SkylaLog.error("LIVE", t)
            return
        }
        if (n.ready) {
            synchronized(waiting) {
                ready = true
                while (waiting.isNotEmpty()) ws.send(waiting.removeFirst())
            }
            if (Prefs.liveModel != order[at]) Prefs.liveModel = order[at]
            SkylaLog.add("LIVE", "connected to ${order[at]} in ${SystemClock.elapsedRealtime() - began} ms")
            main.post { if (!over) listener.onLiveReady() }
        }
        if (n.interrupted) quiet()
        if (n.user.isNotEmpty()) {
            lastActive = SystemClock.elapsedRealtime()
            main.post { if (!over) listener.onLiveUser(n.user) }
        }
        if (n.skyla.isNotEmpty()) main.post { if (!over) listener.onLiveSkyla(n.skyla) }
        for (a in n.audio) {
            lastActive = SystemClock.elapsedRealtime()
            val pcm = runCatching { Base64.decode(a, Base64.DEFAULT) }.getOrNull() ?: continue
            if (userDoneAt > 0) {
                SkylaLog.add("SPEED", "live answer started ${SystemClock.elapsedRealtime() - userDoneAt} ms after your last word")
                userDoneAt = 0
            }
            val now = SystemClock.elapsedRealtime()
            playingUntil = maxOf(playingUntil, now) + pcm.size / 48L
            play.put(pcm)
        }
        for (c in n.calls) {
            lastActive = SystemClock.elapsedRealtime()
            if (c.name == "end_talk") {
                val left = (playingUntil - SystemClock.elapsedRealtime()).coerceIn(0, 6000)
                main.postDelayed({ finish("said bye", false) }, left + 300)
                continue
            }
            main.post {
                if (!over) listener.onLiveCall(c) { result -> if (!over) say(LiveWire.answer(c, result)) }
            }
        }
        if (n.leaving) SkylaLog.add("LIVE", "Google is about to close this talk")
    }

    private fun quiet() {
        play.clear()
        flush = true
        playingUntil = 0
    }

    private val watch = object : Runnable {
        private var was = false
        override fun run() {
            if (over) return
            val now = SystemClock.elapsedRealtime()
            if (playing != was) {
                was = playing
                listener.onLiveSpeaking(was)
            }
            if (!ready && now - began > 9000) return finish("Google took too long to answer.", true)
            if (UnlockGate.needsUnlock(ctx)) return finish("phone locked", false)
            if (!playing && now - maxOf(lastActive, playingUntil) > 25_000) return finish("quiet for a while", false)
            main.postDelayed(this, 120)
        }
    }

    private fun finish(why: String, trouble: Boolean) {
        synchronized(this) {
            if (over) return
            over = true
        }
        runCatching { socket?.close(1000, null) }
        play.clear()
        play.put(ByteArray(0))
        client.dispatcher.executorService.shutdown()
        main.post { listener.onLiveEnd(why, trouble) }
    }

    fun offer(pcm: ShortArray, size: Int, gate: EchoGate, before: ArrayDeque<ShortArray>) {
        var sum = 0.0
        for (i in 0 until size) sum += (pcm[i] / 32768.0) * (pcm[i] / 32768.0)
        val rms = sqrt(sum / size.coerceAtLeast(1))
        val talking = playing
        val now = SystemClock.elapsedRealtime()
        if (rms > 0.02 && !talking) userDoneAt = now
        if (!gate.pass(rms, talking)) {
            before.addLast(pcm.copyOf(size))
            while (before.size > 6) before.removeFirst()
            send(ShortArray(size), size)
            return
        }
        if (talking) quiet()
        while (before.isNotEmpty()) before.removeFirst().let { send(it, it.size) }
        send(pcm, size)
    }

    private fun send(pcm: ShortArray, size: Int) {
        val b = ByteArray(size * 2)
        for (i in 0 until size) {
            b[i * 2] = pcm[i].toInt().toByte()
            b[i * 2 + 1] = (pcm[i].toInt() shr 8).toByte()
        }
        val json = LiveWire.audio(Base64.encodeToString(b, Base64.NO_WRAP))
        synchronized(waiting) {
            if (ready) socket?.send(json) else {
                waiting.addLast(json)
                while (waiting.size > 150) waiting.removeFirst()
            }
        }
    }

    private fun headphones(): Boolean {
        val worn = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET, 26)
        return ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { it.type in worn } == true
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return finish("I can't use the microphone.", true)
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) }
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var r: AudioRecord? = null
        for (i in 0 until 12) {
            r = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, 12800)) }.getOrNull()
            if (r?.state == AudioRecord.STATE_INITIALIZED) break
            r?.release()
            r = null
            if (over) return
            Thread.sleep(80)
        }
        val rec = r ?: return finish("I can't reach the microphone right now.", true)
        val echo = runCatching { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true } else null }.getOrNull()
        val noise = runCatching { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true } else null }.getOrNull()
        val gate = EchoGate(headphones())
        val before = ArrayDeque<ShortArray>()
        val buf = ShortArray(640)
        try {
            rec.startRecording()
            while (!over) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) {
                    Thread.sleep(20)
                    continue
                }
                offer(buf, n, gate, before)
            }
        } catch (t: Throwable) {
            SkylaLog.error("LIVE", t)
        } finally {
            runCatching { rec.stop() }
            rec.release()
            runCatching { echo?.release() }
            runCatching { noise?.release() }
        }
    }

    private fun speak() {
        val rate = 24000
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(min, 9600))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            t.play()
            while (!over) {
                val pcm = play.take()
                if (over || pcm.isEmpty()) break
                flush = false
                var i = 0
                while (i < pcm.size && !flush && !over) {
                    val n = minOf(1920, pcm.size - i)
                    t.write(pcm, i, n)
                    i += n
                }
                if (flush) {
                    t.pause()
                    t.flush()
                    t.play()
                }
            }
        } catch (e: Throwable) {
            SkylaLog.error("LIVE", e)
        } finally {
            runCatching { t.pause() }
            runCatching { t.flush() }
            t.release()
        }
    }

    companion object {
        fun problem(ctx: Context): String? = when {
            !Prefs.liveTalk -> "Live talk is off. Turn it on in my settings, under Smart answers. It sends your voice to Google while you talk."
            Prefs.keyFor(LiveWire.ENDPOINT).isBlank() -> "Live talk needs your free Google key. Add it in my settings under Smart answers."
            !Net.isOnline(ctx) -> "Live talk needs internet, and I'm offline right now."
            UnlockGate.needsUnlock(ctx) -> "Unlock your phone and ask me again."
            else -> null
        }
    }
}
