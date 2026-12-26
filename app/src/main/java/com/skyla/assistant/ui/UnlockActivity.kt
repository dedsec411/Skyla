package com.skyla.assistant.ui

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.CoreOrb
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UnlockGate {
    fun needsUnlock(ctx: Context): Boolean {
        val km = ctx.getSystemService(KeyguardManager::class.java) ?: return true
        val pm = ctx.getSystemService(PowerManager::class.java) ?: return true
        return km.isDeviceLocked || km.isKeyguardLocked || !pm.isInteractive
    }
}

object LockHud {
    @Volatile var current: java.lang.ref.WeakReference<UnlockActivity>? = null

    fun isLockScreenUp(): Boolean = current?.get()?.let { !it.isFinishing && it.lockMode && it.hasWindowFocus() } == true

    @Suppress("DEPRECATION")
    fun wakeScreen(ctx: Context) {
        val pm = ctx.getSystemService(PowerManager::class.java) ?: return
        if (pm.isInteractive) return
        try {
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "skyla:hud"
            ).acquire(3000)
        } catch (t: Throwable) {
            SkylaLog.error("LOCK", t)
        }
    }

    private var screenHold: PowerManager.WakeLock? = null

    @Suppress("DEPRECATION")
    @Synchronized fun holdScreen(ctx: Context, on: Boolean) {
        try {
            if (!on) {
                screenHold?.let { if (it.isHeld) it.release() }
                screenHold = null
                return
            }
            val pm = ctx.getSystemService(PowerManager::class.java) ?: return
            val lock = screenHold ?: pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "skyla:talking"
            ).apply { setReferenceCounted(false) }.also { screenHold = it }
            lock.acquire(40_000)
        } catch (t: Throwable) {
            SkylaLog.error("LOCK", t)
        }
    }

    fun lockWaiting(): Boolean = current?.get()?.let { !it.isFinishing && it.lockMode } == true

    @Volatile private var checking = 0

    fun openOwn(ctx: Context, intent: Intent, what: String) {
        wakeScreen(ctx)
        val c = intent.component?.className.orEmpty()
        if (intent.component?.packageName == ctx.packageName && (c.endsWith(".MadadActivity") || c.endsWith(".AlertActivity"))) open(ctx, intent, what)
    }

    private fun open(ctx: Context, intent: Intent, what: String) {
        val started = try {
            (SkylaAccessibilityService.instance ?: ctx).startActivity(intent)
            true
        } catch (t: Throwable) {
            SkylaLog.error("LOCK", t)
            false
        }
        val id = ++checking
        val own = what in setOf("madad screen", "guard screen", "find screen")
        Handler(Looper.getMainLooper()).postDelayed({
            if (id != checking || !UnlockGate.needsUnlock(ctx)) return@postDelayed
            val seen = current?.get()?.hasWindowFocus() == true || ctx.getSystemService(PowerManager::class.java)?.isInteractive != true
            if (started && (own || current?.get()?.isFinishing == false)) SkylaLog.add("LOCK", if (seen || own) "$what is up" else "$what opened but isn't in front")
            else SkylaLog.add("LOCK", "Android blocked the $what (display over apps ${if (android.provider.Settings.canDrawOverlays(ctx)) "on" else "off"}, accessibility ${if (SkylaAccessibilityService.instance != null) "on" else "off"})")
        }, 1500)
    }

    fun show(ctx: Context) {
        val i = Intent(ctx, UnlockActivity::class.java)
            .putExtra("hud", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        wakeScreen(ctx)
        open(ctx, i, "assistant screen")
    }

    fun askUnlock(ctx: Context) {
        val i = Intent(ctx, UnlockActivity::class.java)
            .putExtra("unlock", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        wakeScreen(ctx)
        open(ctx, i, "unlock screen")
    }

    fun showLock(ctx: Context) {
        val i = Intent(ctx, UnlockActivity::class.java)
            .putExtra("lock", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        open(ctx, i, "lock screen")
    }

    fun close() {
        val a = current?.get() ?: return
        a.runOnUiThread {
            if (a.isFinishing) return@runOnUiThread
            if (a.lockMode) {
                a.endHud()
            } else {
                current = null
                a.finish()
                a.overridePendingTransition(0, 0)
            }
        }
    }

    fun closeAll() {
        val a = current?.get() ?: return
        current = null
        a.runOnUiThread {
            if (!a.isFinishing) {
                a.finish()
                a.overridePendingTransition(0, 0)
            }
        }
    }
}

class UnlockActivity : ComponentActivity() {

    private var openShadeAfter = false
    private var askNow = false
    private val hudState = mutableStateOf(false)
    private val lockState = mutableStateOf(false)
    private var hud: Boolean
        get() = hudState.value
        set(v) {
            hudState.value = v
        }
    var lockMode: Boolean
        get() = lockState.value
        private set(v) {
            lockState.value = v
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hud = intent?.getBooleanExtra("hud", false) == true
        askNow = intent?.getBooleanExtra("unlock", false) == true
        lockMode = intent?.getBooleanExtra("lock", false) == true || askNow
        if (!hud && !lockMode) { finish(); return }
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(!lockMode || askNow)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or if (lockMode) 0 else WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        if (!lockMode) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        LockHud.current = java.lang.ref.WeakReference(this)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (lockMode) {
                    if (hud) SkylaService.send(this@UnlockActivity, SkylaService.ACTION_CANCEL)
                    return
                }
                finish()
            }
        })
        setContent {
            SkylaTheme {
                val status by SkylaState.status.collectAsState()
                val locked = lockState.value
                val showHud = hudState.value
                val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        now.longValue = System.currentTimeMillis()
                        kotlinx.coroutines.delay(1000 - System.currentTimeMillis() % 1000)
                    }
                }
                val battery = remember { mutableIntStateOf(-1) }
                val charging = remember { mutableStateOf(false) }
                DisposableEffect(Unit) {
                    val r = object : BroadcastReceiver() {
                        override fun onReceive(c: Context, i: Intent) {
                            val lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                            val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                            if (lv >= 0 && sc > 0) battery.intValue = lv * 100 / sc
                            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                            charging.value = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
                        }
                    }
                    androidx.core.content.ContextCompat.registerReceiver(
                        this@UnlockActivity, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                    )?.let { r.onReceive(this@UnlockActivity, it) }
                    onDispose {
                        try {
                            unregisterReceiver(r)
                        } catch (_: Throwable) {
                        }
                    }
                }

                val notes = remember { mutableStateOf(emptyList<String>()) }
                LaunchedEffect(locked) {
                    while (locked && com.skyla.assistant.core.Prefs.lockNotes) {
                        notes.value = try {
                            com.skyla.assistant.access.SkylaNotificationListener.instance?.recent(12)?.map { it.app } ?: emptyList()
                        } catch (_: Throwable) {
                            emptyList()
                        }
                        kotlinx.coroutines.delay(5000)
                    }
                }
                val swipe = remember { mutableStateOf(0f) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(locked, showHud) {
                            if (!locked || showHud) return@pointerInput
                            detectVerticalDragGestures(
                                onDragStart = { swipe.value = 0f },
                                onDragEnd = {
                                    if (swipe.value < -120.dp.toPx()) requestUnlock(false)
                                    swipe.value = 0f
                                },
                                onDragCancel = { swipe.value = 0f }
                            ) { _, dy -> swipe.value += dy }
                        }
                ) {
                    HudBackground()
                    Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val is24 = android.text.format.DateFormat.is24HourFormat(this@UnlockActivity)
                        Text(
                            SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.US).format(Date(now.longValue)),
                            fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 64.sp, color = Sky.Text,
                            style = TextStyle(shadow = Shadow(Sky.Electric.copy(alpha = 0.8f), Offset.Zero, 32f))
                        )
                        if (locked) {
                            Spacer(Modifier.height(4.dp))
                            val date = SimpleDateFormat("EEEE · d MMMM", Locale.US).format(Date(now.longValue)).uppercase(Locale.US)
                            val bat = if (battery.intValue >= 0) "   ·   " + (if (charging.value) "⚡" else "") + "${battery.intValue}%" else ""
                            Text(date + bat, fontFamily = Sky.Orbitron, fontSize = 11.sp, color = Sky.Ice, letterSpacing = 2.sp)
                        }
                        Spacer(Modifier.height(26.dp))
                        Box(
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = locked && !showHud
                            ) {
                                SkylaService.send(this@UnlockActivity, SkylaService.ACTION_LISTEN)
                            }
                        ) {
                            CoreOrb(
                                if (showHud) status.mode else if (status.mode == Mode.SPEAKING) Mode.SPEAKING else Mode.WAKE,
                                size = 210.dp
                            )
                        }
                        Spacer(Modifier.height(30.dp))
                        Text(
                            when {
                                showHud -> when (status.mode) {
                                    Mode.LISTENING -> "LISTENING"
                                    Mode.THINKING -> "THINKING"
                                    Mode.SPEAKING -> "SKYLA"
                                    else -> "READY"
                                }
                                locked -> "SKYLA"
                                else -> "UNLOCK TO CONTINUE"
                            },
                            fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            color = if (showHud || locked) Sky.Ice else Sky.Copper, letterSpacing = 3.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        val line = when {
                            showHud && status.mode == Mode.LISTENING -> status.heard.ifBlank { "Go ahead, I'm listening…" }
                            showHud -> status.reply.ifBlank { status.heard }
                            notes.value.isNotEmpty() -> {
                                val apps = notes.value.distinct()
                                val names = if (apps.size <= 2) apps.joinToString(" and ") else apps.take(2).joinToString(", ") + " and ${apps.size - 2} more"
                                "${notes.value.size} new from $names"
                            }
                            else -> "Say “Skyla” or tap the core"
                        }
                        Text(
                            line,
                            fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Sky.Text, textAlign = TextAlign.Center,
                            maxLines = 4,
                            modifier = Modifier.clickable(enabled = locked && !showHud) { requestUnlock(true) }
                        )
                        Spacer(Modifier.height(30.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(Sky.Panel)
                                .clickable {
                                    when {
                                        locked && showHud -> SkylaService.send(this@UnlockActivity, SkylaService.ACTION_CANCEL)
                                        locked -> requestUnlock(false)
                                        else -> {
                                            SkylaService.send(this@UnlockActivity, SkylaService.ACTION_CANCEL)
                                            finish()
                                        }
                                    }
                                }
                                .padding(horizontal = 32.dp, vertical = 18.dp)
                        ) {
                            Text(
                                when {
                                    showHud -> "CLOSE"
                                    locked -> "UNLOCK"
                                    else -> "CANCEL"
                                },
                                fontFamily = Sky.Orbitron, fontSize = 12.sp, color = Sky.Text
                            )
                        }
                    }
                    if (locked && !showHud) {
                        Text(
                            "SWIPE UP TO UNLOCK",
                            fontFamily = Sky.Orbitron, fontSize = 9.sp, color = Sky.TextDim, letterSpacing = 3.sp,
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 22.dp)
                        )
                    }
                }
            }
        }
    }

    fun endHud() {
        hud = false
        if (lockMode) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun requestUnlock(openShade: Boolean) {
        SkylaLog.add("LOCK", "unlock requested")
        openShadeAfter = openShade
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= 26) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    proceed()
                }

                override fun onDismissCancelled() {
                    openShadeAfter = false
                    SkylaLog.add("LOCK", "unlock cancelled")
                }

                override fun onDismissError() {
                    SkylaLog.add("LOCK", "unlock error, returning to system lock")
                    openShadeAfter = false
                    finish()
                }
            })
        } else {
            proceed()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && lockMode) SkylaLog.add("LOCK", "lock screen focused")
    }

    override fun onResume() {
        super.onResume()
        if (hud) return
        if (lockMode) {
            val km = getSystemService(KeyguardManager::class.java)
            if (askNow) {
                askNow = false
                requestUnlock(false)
                return
            }
            if (km != null && !km.isKeyguardLocked && getSystemService(PowerManager::class.java)?.isInteractive == true) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (!isFinishing && lockMode && !hud && km.isKeyguardLocked.not()) {
                        SkylaLog.add("LOCK", "phone not locked, closing lock screen")
                        LockHud.closeAll()
                    }
                }, 700)
            }
            return
        }

    }

    private fun proceed() {

        val shade = openShadeAfter
        openShadeAfter = false
        if (LockHud.current?.get() === this) LockHud.current = null
        finish()
        overridePendingTransition(0, 0)
        if (shade) {
            Handler(Looper.getMainLooper()).postDelayed({
                SkylaAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }, 450)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when {
            intent.getBooleanExtra("unlock", false) -> {
                lockMode = true
                hud = false
                askNow = true
            }
            intent.getBooleanExtra("lock", false) -> {
                if (hud) return
                lockMode = true
                if (Build.VERSION.SDK_INT >= 27) setTurnScreenOn(false)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            intent.getBooleanExtra("hud", false) -> {
                hud = true
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true)
            }
            else -> finish()
        }
    }

    override fun onDestroy() {
        if (LockHud.current?.get() === this) LockHud.current = null
        super.onDestroy()
    }
}
