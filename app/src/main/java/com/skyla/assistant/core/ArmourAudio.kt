package com.skyla.assistant.core

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.skyla.assistant.BuildConfig

/** Only an explicit assistant session may own a temporary communication route.
 * Main-thread lifecycle. Audio workers see the selected output only after confirmation.
 * Leave audio mode and the system's existing call policy alone.
 */
object ArmourAudio {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var manager: AudioManager? = null
    private var monitor: Runnable? = null
    @Volatile var output: AudioDeviceInfo? = null
        private set

    fun enabled(ctx: Context) = ctx.getSharedPreferences("armour", Context.MODE_PRIVATE)
        .getBoolean("bluetooth", false)

    fun enable(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences("armour", Context.MODE_PRIVATE).edit().putBoolean("bluetooth", value).apply()
    }

    private fun log(event: String) {
        if (BuildConfig.DEBUG) Log.i("SkylaArmour", event)
    }

    fun input(ctx: Context): AudioDeviceInfo? {
        val type = output?.type ?: return null
        return runCatching {
            ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_INPUTS)
                ?.singleOrNull { it.type == type }
        }.getOrNull()
    }

    fun release() {
        monitor?.let { main.removeCallbacks(it) }
        monitor = null
        output = null
        val am = manager ?: return
        manager = null
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching { am.clearCommunicationDevice() }
                .onSuccess { log("route_released") }
                .onFailure { log("release_failed") }
        }
    }

    fun begin(ctx: Context, onReady: () -> Unit, onLost: () -> Unit) {
        release()
        if (Build.VERSION.SDK_INT < 31 || !enabled(ctx)) return onReady()
        val am = ctx.getSystemService(AudioManager::class.java) ?: return onReady()
        val target = runCatching {
            am.availableCommunicationDevices.singleOrNull { ArmourPolicy.bluetooth(it.type) }
        }.getOrNull() ?: return onReady()
        if (am.mode != AudioManager.MODE_NORMAL) return onLost()
        if (!runCatching { am.setCommunicationDevice(target) }.getOrDefault(false)) {
            log("route_declined")
            return onReady()
        }
        manager = am
        log("route_requested type=${target.type}")
        val start = SystemClock.elapsedRealtime()
        val check = object : Runnable {
            override fun run() {
                if (monitor !== this) return
                val elapsed = SystemClock.elapsedRealtime() - start
                val selected = runCatching { am.communicationDevice?.id == target.id }.getOrDefault(false)
                val state = ArmourPolicy.step(elapsed, output != null, selected,
                    am.mode != AudioManager.MODE_NORMAL || !enabled(ctx))
                when (state) {
                    ArmourPolicy.Step.END -> {
                        release()
                        return onLost()
                    }
                    ArmourPolicy.Step.FALLBACK -> {
                        log("route_timeout")
                        release()
                        return onReady()
                    }
                    ArmourPolicy.Step.READY -> {
                        output = target
                        log("route_ready type=${target.type}")
                        onReady()
                    }
                    ArmourPolicy.Step.WAIT -> Unit
                }
                if (monitor === this) main.postDelayed(this, if (output == null) 80 else 250)
            }
        }
        monitor = check
        main.post(check)
    }
}

internal object ArmourPolicy {
    enum class Step { WAIT, READY, FALLBACK, END }

    fun bluetooth(type: Int) = type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        type == AudioDeviceInfo.TYPE_BLE_HEADSET

    fun step(elapsed: Long, active: Boolean, selected: Boolean, interrupted: Boolean) = when {
        interrupted || elapsed >= 90_000 || (active && !selected) -> Step.END
        active -> Step.WAIT
        selected -> Step.READY
        elapsed >= 3_000 -> Step.FALLBACK
        else -> Step.WAIT
    }
}
