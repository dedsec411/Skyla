package com.skyla.assistant.actions

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.Vibrator
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object Siren {
    enum class Tune { HELLO, WARN, WAIL }

    private const val RATE = 22050
    @Volatile private var turn = 0
    @Volatile var playing = false
        private set
    @Volatile var due = false

    internal fun wave(tune: Tune): ShortArray {
        val seconds = when (tune) {
            Tune.HELLO -> 2.4
            Tune.WARN -> 0.8
            Tune.WAIL -> 1.2
        }
        val out = ShortArray((RATE * seconds).toInt())
        var phase = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / RATE
            val (hz, amp) = when (tune) {
                Tune.HELLO -> {
                    val k = (t / 0.17).toInt()
                    val at = t - k * 0.17
                    if (k < 6) doubleArrayOf(1319.0, 1760.0, 2093.0, 1319.0, 1760.0, 2637.0)[k] to exp(-at * 9) * minOf(1.0, at * 200) else 0.0 to 0.0
                }
                Tune.WARN -> if (t % 0.4 < 0.16) 2400.0 to 0.8 else 0.0 to 0.0
                Tune.WAIL -> (if (t < 0.6) 900 + 2100 * t / 0.6 else 3000 - 2100 * (t - 0.6) / 0.6) to 1.0
            }
            phase += 2 * PI * hz / RATE
            val s = sin(phase)
            out[i] = ((if (tune == Tune.HELLO) s else (s * 2.2).coerceIn(-1.0, 1.0)) * amp * 32000).toInt().toShort()
        }
        return out
    }

    @Synchronized fun start(ctx: Context, tune: Tune, forMs: Long, light: Boolean, onEnd: () -> Unit = {}) {
        halt()
        val app = ctx.applicationContext
        val mine = ++turn
        playing = true
        due = false
        val am = app.getSystemService(AudioManager::class.java)
        if (Prefs.alarmVolumeOld < 0 && am != null) Prefs.alarmVolumeOld = am.getStreamVolume(AudioManager.STREAM_ALARM)
        fun loud() {
            if (am == null) return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val want = if (tune == Tune.WARN) (max * 7 + 9) / 10 else max
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < want) runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, want, 0) }
        }
        loud()
        val end = android.os.SystemClock.elapsedRealtime() + forMs
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            var t: AudioTrack? = null
            try {
                val pcm = wave(tune)
                val room = maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE / 2)
                t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(room)
                    .build()
                t.play()
                var at = 0
                while (mine == turn && android.os.SystemClock.elapsedRealtime() < end) {
                    val n = t.write(pcm, at, minOf(RATE / 10, pcm.size - at))
                    if (n <= 0) break
                    at = (at + n) % pcm.size
                }
            } catch (e: Throwable) {
                SkylaLog.error("SIREN", e)
            } finally {
                runCatching { t?.pause() }
                runCatching { t?.flush() }
                runCatching { t?.release() }
            }
        }, "skyla-siren-sound").start()
        Thread({
            val vib = app.getSystemService(Vibrator::class.java)
            val cm = app.getSystemService(CameraManager::class.java)
            val lamp = if (!light) null else runCatching { cm?.cameraIdList?.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
            var on = false
            var n = 0
            while (mine == turn && android.os.SystemClock.elapsedRealtime() < end) {
                on = !on
                if (lamp != null) runCatching { cm?.setTorchMode(lamp, on) }
                if (n % 4 == 0) runCatching { vib?.vibrate(VibrationEffect.createOneShot(600, 255)) }
                if (n % 3 == 0) loud()
                n++
                Thread.sleep(250)
            }
            if (lamp != null) runCatching { cm?.setTorchMode(lamp, false) }
            runCatching { vib?.cancel() }
            if (mine == turn) {
                stop(app)
                onEnd()
            }
        }, "skyla-siren").start()
    }

    private fun halt() {
        turn++
    }

    @Synchronized fun stop(ctx: Context) {
        halt()
        playing = false
        restore(ctx)
    }

    fun restore(ctx: Context) {
        val old = Prefs.alarmVolumeOld
        if (old < 0) return
        Prefs.alarmVolumeOld = -1
        runCatching { ctx.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, old, 0) }
    }
}
