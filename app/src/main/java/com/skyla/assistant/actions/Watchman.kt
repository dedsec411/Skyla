package com.skyla.assistant.actions

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.brain.Pehra
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.AlertActivity
import com.skyla.assistant.ui.LockHud

@SuppressLint("StaticFieldLeak")
object Watchman : SensorEventListener {
    enum class State { OFF, ARMING, ON, WARNING, ALARM }

    const val DELAY = 8000L
    private const val WARNING = 5000L
    private const val ALARM = 60_000L

    @Volatile var state = State.OFF
        private set
    private val main = Handler(Looper.getMainLooper())
    private val sense = Pehra.Sense()
    private var app: Context? = null
    private var wake: PowerManager.WakeLock? = null
    private var charging = false
    private var unplugged = false
    private var movedAt = 0L
    @Volatile private var quietUntil = 0L
    private var trips = 0

    private fun locked(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    fun hasLock(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_USER_PRESENT -> stop("unlocked")
                Intent.ACTION_POWER_DISCONNECTED -> if (charging && (state == State.ON || state == State.WARNING)) {
                    unplugged = true
                    SkylaLog.add("PEHRA", "charger pulled out")
                    if (state == State.ON) warn()
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    charging = true
                    unplugged = false
                }
            }
        }
    }

    @Synchronized fun arm(ctx: Context, delay: Long = DELAY) {
        stop("arming again")
        val a = ctx.applicationContext
        app = a
        state = State.ARMING
        trips = 0
        unplugged = false
        wake = runCatching { a.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "skyla:pehra")?.apply { setReferenceCounted(false); acquire(12 * 3_600_000L) } }.getOrNull()
        ContextCompat.registerReceiver(a, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }, ContextCompat.RECEIVER_EXPORTED)
        main.postDelayed({
            if (state != State.ARMING) return@postDelayed
            if (!locked(a)) SkylaAccessibilityService.instance?.takeIf { android.os.Build.VERSION.SDK_INT >= 28 }?.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            main.postDelayed({ if (state == State.ARMING) begin(a) }, if (locked(a)) 0L else 2500L)
        }, delay)
    }

    private fun begin(a: Context) {
        if (!locked(a)) {
            stop("phone was not locked")
            Notifs.pehra(a, "Pehra nahi laga", "Phone lock nahi hua. Screen band karein, phir dobara kahein.")
            return
        }
        charging = (a.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        sense.reset()
        val sm = a.getSystemService(SensorManager::class.java)
        val s = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val ok = s != null && sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL, main)
        if (!ok && !charging) {
            stop("no motion sensor")
            Notifs.pehra(a, "Pehra nahi laga", "Is phone ka motion sensor kaam nahi kar raha.")
            return
        }
        state = State.ON
        Notifs.pehra(a, "Pehra laga hua hai", "Kisi ne phone hilaya to alarm bajega. Unlock karne se band hota hai.", true)
        SkylaLog.add("PEHRA", "on guard" + if (charging) ", charging" else "")
        main.post(check)
    }

    private val check = object : Runnable {
        override fun run() {
            val a = app ?: return
            if (state == State.OFF) return
            if (state != State.ARMING && !locked(a)) {
                stop("unlocked")
                return
            }
            main.postDelayed(this, 1000)
        }
    }

    fun quiet(ms: Long) {
        if (state == State.ON) quietUntil = SystemClock.elapsedRealtime() + ms
    }

    override fun onSensorChanged(e: SensorEvent) {
        val a = app ?: return
        if (state != State.ON && state != State.WARNING && state != State.ALARM) return
        val now = SystemClock.elapsedRealtime()
        if (state == State.ON) {
            val mode = a.getSystemService(AudioManager::class.java)?.mode ?: AudioManager.MODE_NORMAL
            if (mode != AudioManager.MODE_NORMAL) quietUntil = now + 4000
            if (now < quietUntil) {
                sense.reset()
                return
            }
        }
        if (!sense.offer(e.values[0], e.values[1], e.values[2])) return
        movedAt = now
        if (state == State.ON) {
            SkylaLog.add("PEHRA", "the phone moved")
            warn()
        }
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

    private fun warn() {
        val a = app ?: return
        state = State.WARNING
        movedAt = SystemClock.elapsedRealtime()
        sense.reset()
        if (Actions.dryRun) SkylaLog.add("DRYRUN", "would beep and then sound the siren")
        else {
            Siren.start(a, Siren.Tune.WARN, WARNING + 1500, false)
            LockHud.openOwn(a, AlertActivity.intent(a, "guard"), "guard screen")
        }
        val began = SystemClock.elapsedRealtime()
        main.postDelayed({
            if (state != State.WARNING) return@postDelayed
            if (!unplugged && movedAt <= began + 1800) {
                Siren.stop(a)
                SkylaLog.add("PEHRA", "put back, still on guard")
                rearm(a)
                return@postDelayed
            }
            state = State.ALARM
            trips++
            SkylaLog.add("PEHRA", "siren")
            if (Actions.dryRun) {
                rearm(a)
                return@postDelayed
            }
            Siren.start(a, Siren.Tune.WAIL, ALARM, true) { main.post { if (state == State.ALARM) rearm(a) } }
        }, WARNING)
    }

    private fun rearm(a: Context) {
        AlertActivity.close()
        unplugged = false
        charging = (a.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        sense.reset()
        quietUntil = SystemClock.elapsedRealtime() + 1500
        state = State.ON
    }

    @Synchronized fun stop(why: String) {
        val a = app
        if (state == State.OFF || a == null) return
        val was = state
        state = State.OFF
        app = null
        main.removeCallbacksAndMessages(null)
        runCatching { a.getSystemService(SensorManager::class.java)?.unregisterListener(this) }
        runCatching { a.unregisterReceiver(receiver) }
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        wake = null
        if (was == State.WARNING || was == State.ALARM) Siren.stop(a)
        AlertActivity.close()
        Notifs.pehraOff(a)
        SkylaLog.add("PEHRA", "off ($why), alarms $trips")
        if (trips > 0 && why == "unlocked") {
            Notifs.pehra(a, "Kisi ne phone chhera", "Aap ke peeche alarm $trips dafa baja.")
            Handler(Looper.getMainLooper()).postDelayed({ SkylaService.say(a, "Someone moved your phone $trips ${if (trips == 1) "time" else "times"} while you were away.") }, 1200)
        }
    }
}
