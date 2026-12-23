package com.skyla.assistant.service

import com.skyla.assistant.core.ArmourAudio

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.skyla.assistant.R
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.brain.Brain
import com.skyla.assistant.brain.CommandParser
import com.skyla.assistant.brain.Persona
import com.skyla.assistant.brain.Reply
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.ears.GoogleStt
import com.skyla.assistant.ears.ListenEngine
import com.skyla.assistant.ears.VoiceEnrollment
import com.skyla.assistant.overlay.SkylaOverlay
import com.skyla.assistant.ui.HomeActivity
import com.skyla.assistant.ui.UnlockGate
import kotlinx.coroutines.isActive
import com.skyla.assistant.voice.SkylaVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class SkylaService : LifecycleService(), ListenEngine.Listener {

    companion object {
        const val ACTION_START = "com.skyla.START"
        const val ACTION_LISTEN = "com.skyla.LISTEN_NOW"
        const val ACTION_STOP = "com.skyla.STOP"
        const val ACTION_TOGGLE_WAKE = "com.skyla.TOGGLE_WAKE"
        const val ACTION_SAY = "com.skyla.SAY"
        const val ACTION_ASK = "com.skyla.ASK"
        const val ACTION_TEXT = "com.skyla.TEXT"
        const val ACTION_REFRESH = "com.skyla.REFRESH"
        const val ACTION_VOICE_SETUP = "com.skyla.VOICE_SETUP"
        const val ACTION_INTRO = "com.skyla.INTRO"
        const val ACTION_CANCEL = "com.skyla.CANCEL"
        const val ACTION_INJECT = "com.skyla.INJECT"
        const val EXTRA_TEXT = "text"
        private const val EXTRA_ASSISTANT = "assistant_entry"

        @Volatile var running = false
            private set

        fun say(context: Context, text: String) = send(context, ACTION_SAY, text)

        fun ask(context: Context, question: String) = send(context, ACTION_ASK, question)

        fun send(context: Context, action: String, text: String? = null, assistantEntry: Boolean = false) {
            val i = Intent(context, SkylaService::class.java).setAction(action)
            if (assistantEntry) i.putExtra(EXTRA_ASSISTANT, true)
            if (text != null) i.putExtra(EXTRA_TEXT, text)
            try {
                if (running) context.startService(i) else ContextCompat.startForegroundService(context, i)
            } catch (_: Throwable) {
                try {
                    ContextCompat.startForegroundService(context, i)
                } catch (t: Throwable) {
                    SkylaLog.error("SERVICE", t)
                }
            }
        }
    }

    private lateinit var engine: ListenEngine
    private lateinit var stt: GoogleStt
    private var overlay: SkylaOverlay? = null
    private val handler = Handler(Looper.getMainLooper())
    private var brainJob: Job? = null
    private var pausedForCall = false
    private var tone: ToneGenerator? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                VoiceEnrollment.cancel()
                cancelSession()
            } else if (intent.action == Intent.ACTION_SCREEN_ON && isIdleMode()) {
                goIdle()
            }
            if (!Prefs.skylaLock || inCall()) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            val km = getSystemService(android.app.KeyguardManager::class.java) ?: return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (!pm.isInteractive) com.skyla.assistant.ui.LockHud.showLock(this@SkylaService)
                }
                Intent.ACTION_SCREEN_ON -> {
                    // Samsung can defer or drop an activity launch while the display is off.
                    handler.postDelayed({
                        if (Prefs.skylaLock && pm.isInteractive && km.isKeyguardLocked && !inCall() &&
                            !com.skyla.assistant.ui.LockHud.isLockScreenUp() &&
                            !inConvo) {
                            SkylaLog.add("LOCK", "screen-on retry")
                            com.skyla.assistant.ui.LockHud.showLock(this@SkylaService)
                        }
                    }, 100)
                }
            }
        }
    }

    private val unlockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            com.skyla.assistant.ui.LockHud.closeAll()
        }
    }
    @Volatile private var turn = 0
    private var inConvo = false
    private var convoScreenWasOff = false

    private var wakePrompted = false
    private var wakeTicks = 0

    override fun onCreate() {
        super.onCreate()
        running = true
        SkylaState.set(Mode.LOADING)
        engine = ListenEngine(this, this)
        stt = GoogleStt(this)
        if (!goForeground()) {
            running = false
            SkylaState.set(Mode.OFF)
            SkylaLog.add("SERVICE", "could not start in foreground (Android blocked it from the background)")
            stopSelf()
            return
        }
        SkylaLog.add("SERVICE", "started")
        engine.start()
        SkylaVoice.warmUp(this)
        handler.postDelayed({ SkylaVoice.prewarm(this, Persona.instant) }, 2500)
        overlay = SkylaOverlay(this, lifecycleScope)
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
        } catch (_: Throwable) {
        }
        watchNetwork()
        try {
            ContextCompat.registerReceiver(this, unlockReceiver, android.content.IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED)
            ContextCompat.registerReceiver(this, screenReceiver, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                addAction(Intent.ACTION_SCREEN_ON)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (t: Throwable) {
            SkylaLog.error("SERVICE", t)
        }
        if (isIdleMode()) goIdle()
        handler.postDelayed(callWatcher, 3000)
    }

    private fun goForeground(): Boolean {
        val n = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                ServiceCompat.startForeground(this, Notifs.ID_SERVICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(Notifs.ID_SERVICE, n)
            }
            true
        } catch (t: Throwable) {
            SkylaLog.error("SERVICE", t)
            false
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val talk = PendingIntent.getService(this, 2, Intent(this, SkylaService::class.java).setAction(ACTION_LISTEN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val toggle = PendingIntent.getService(this, 3, Intent(this, SkylaService::class.java).setAction(ACTION_TOGGLE_WAKE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val wake = Prefs.wakeEnabled
        return NotificationCompat.Builder(this, Notifs.CH_LISTEN)
            .setSmallIcon(R.drawable.ic_skyla_core)
            .setContentTitle("Skyla")
            .setContentText(if (wake) "Ready. Say \"Skyla\", even with the screen off" else "Wake word paused. Tap Talk to chat.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .setColor(0xFF3FA9FF.toInt())
            .addAction(0, "Talk", talk)
            .addAction(0, if (wake) "Pause wake word" else "Resume wake word", toggle)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun refreshNotification() {
        try {
            getSystemService(android.app.NotificationManager::class.java)?.notify(Notifs.ID_SERVICE, buildNotification())
        } catch (_: Throwable) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!running) return START_NOT_STICKY
        if (intent?.action == ACTION_VOICE_SETUP) {
            SkylaState.error("")
            cancelSession()
            return START_STICKY
        }
        if (VoiceEnrollment.active && intent?.action != ACTION_STOP) return START_STICKY
        when (intent?.action) {
            ACTION_LISTEN -> {
                com.skyla.assistant.core.Armour.listenRequested(this)
                if (inCall()) return START_STICKY
                Actions.cancelDeferred()
                Brain.clearPending()
                ArmourAudio.release()
                startConvo()
                if (intent.getBooleanExtra(EXTRA_ASSISTANT, false) && ArmourAudio.enabled(this)) {
                    val pendingTurn = ++turn
                    brainJob?.cancel()
                    SkylaVoice.interrupt()
                    stt.abort()
                    engine.pause()
                    SkylaState.set(Mode.LISTENING)
                    ArmourAudio.begin(this, onReady = {
                        if (pendingTurn == turn && !inCall() && !VoiceEnrollment.active) beginCommand()
                        else cancelSession()
                    }, onLost = { cancelSession() })
                } else beginCommand()
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_WAKE -> {
                Prefs.wakeEnabled = !Prefs.wakeEnabled
                refreshNotification()
                if (isIdleMode()) goIdle()
            }
            ACTION_SAY -> if (!UnlockGate.needsUnlock(this) && !Brain.hasPending()) {
                intent.getStringExtra(EXTRA_TEXT)?.let { speakOnly(it) }
            }
            ACTION_ASK -> intent.getStringExtra(EXTRA_TEXT)?.let { q ->
                if (UnlockGate.needsUnlock(this) || com.skyla.assistant.actions.AppAgent.confirmation == null) {
                    com.skyla.assistant.actions.AppAgent.stop()
                    return@let
                }
                brainJob?.cancel()
                stt.abort()
                Brain.setPending(com.skyla.assistant.brain.Pending.AgentConfirm())
                inConvo = false
                turn++
                thinkStart = System.currentTimeMillis()
                SkylaVoice.interrupt()
                engine.pause()
                respond(Reply(q, expectReply = true), turn)
            }
            ACTION_TEXT -> intent.getStringExtra(EXTRA_TEXT)?.let {
                ArmourAudio.release()
                handleText(it)
            }
            ACTION_INJECT -> if (com.skyla.assistant.BuildConfig.DEBUG) intent.getStringExtra(EXTRA_TEXT)?.let { path ->
                if (isIdleMode()) goIdle()
                engine.inject(path)
            }
            ACTION_REFRESH -> {
                refreshNotification()
                if (isIdleMode()) goIdle()
            }
            ACTION_INTRO -> {
                val initial = turn
                handler.postDelayed({ if (turn == initial && isIdleMode() && !UnlockGate.needsUnlock(this)) speakOnly(Persona.intro()) }, 1200)
            }
            ACTION_CANCEL -> cancelSession()
        }
        return START_STICKY
    }

    private fun cancelSession() {
        turn++
        inConvo = false
        brainJob?.cancel()
        com.skyla.assistant.actions.AppAgent.stop()
        Actions.cancelDeferred()
        stt.abort()
        SkylaVoice.interrupt()
        Brain.clearPending()
        SkylaState.heard("")
        SkylaState.reply("")
        com.skyla.assistant.ui.LockHud.close()
        goIdle()
    }

    private fun isIdleMode(): Boolean {
        val m = SkylaState.status.value.mode
        return m == Mode.WAKE || m == Mode.SLEEPING || m == Mode.LOADING || m == Mode.OFF
    }

    private fun inCall(): Boolean {
        val am = getSystemService(AudioManager::class.java) ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE
    }

    private val callWatcher = object : Runnable {
        override fun run() {
            val m = SkylaState.status.value.mode
            if (inCall()) {
                if (VoiceEnrollment.active) {
                    VoiceEnrollment.cancel()
                    cancelSession()
                }
                if (!isIdleMode()) {
                    cancelSession()
                    pausedForCall = true
                }
                com.skyla.assistant.ui.LockHud.closeAll()
                if (m == Mode.WAKE) {
                    engine.pause()
                    pausedForCall = true
                    SkylaState.set(Mode.SLEEPING)
                }
            } else if (pausedForCall) {
                pausedForCall = false
                goIdle()
            }
            wakeTicks++
            if (wakeTicks % 120 == 0 && SkylaState.status.value.mode == Mode.WAKE) holdWakeLock(true)
            handler.postDelayed(this, 2500)
        }
    }

    private fun holdWakeLock(on: Boolean) {
        try {
            if (on && Prefs.wakeLockEnabled) {
                if (wakeLock == null) {
                    wakeLock = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "skyla:listening")?.apply { setReferenceCounted(false) }
                }
                wakeLock?.acquire(10 * 60 * 1000L)
            } else {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            }
        } catch (t: Throwable) {
            SkylaLog.error("SERVICE", t)
        }
    }

    private fun goIdle() {
        ArmourAudio.release()
        overlay?.hide()
        val t = turn
        handler.postDelayed({
            val m = SkylaState.status.value.mode
            if (t == turn && (m == Mode.WAKE || m == Mode.SLEEPING)) {
                SkylaState.heard("")
                SkylaState.reply("")
            }
        }, 15_000)
        val screenOn = getSystemService(PowerManager::class.java)?.isInteractive == true
        pausedForCall = inCall()
        val step = VoiceEnrollment.state.value
        if (step != null) {
            if (step.recording && !pausedForCall && !UnlockGate.needsUnlock(this)) {
                if (VoiceEnrollment.bluetooth) {
                    engine.pause()
                    fun failed() {
                        engine.pause()
                        VoiceEnrollment.fail(step, "Bluetooth mic unavailable. Check the Armour call connection and retry.")
                    }
                    ArmourAudio.begin(this, onReady = {
                        if (VoiceEnrollment.state.value === step && ArmourAudio.output != null &&
                            !inCall() && !UnlockGate.needsUnlock(this) && Prefs.ownerVoiceEnabled) {
                            engine.enroll()
                        } else {
                            ArmourAudio.release()
                            failed()
                        }
                    }, onLost = { failed() })
                } else engine.enroll()
            } else {
                engine.pause()
                if (step.recording) VoiceEnrollment.fail(step, "Unlock the phone and end any call first.")
            }
            SkylaState.set(Mode.SLEEPING)
            holdWakeLock(false)
        } else if (Prefs.wakeEnabled && (screenOn || Prefs.wakeLockEnabled) && !pausedForCall) {
            engine.listenForWake()
            SkylaState.set(Mode.WAKE)
            holdWakeLock(true)
        } else {
            engine.pause()
            SkylaState.set(Mode.SLEEPING)
            holdWakeLock(false)
        }
    }

    private fun feedback() {
        if (Prefs.haptics) {
            try {
                getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(35, 140))
            } catch (_: Throwable) {
            }
        }
        try {
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
        } catch (_: Throwable) {
        }
    }

    private fun useGoogle(): Boolean = ArmourAudio.output == null && !Prefs.ownerVoiceEnabled && when (Prefs.speechMode) {
        "google" -> stt.available()
        "auto" -> Net.isOnline(this) && stt.available()
        else -> false
    }

    private fun startListeningUi() {
        SkylaState.heard("")
        SkylaState.reply("")
        SkylaState.error("")
        SkylaState.set(Mode.LISTENING)
        overlay?.show()
    }

    override fun onWake(keyword: String) {
        if (VoiceEnrollment.active) return
        Actions.cancelDeferred()
        turn++
        Brain.clearPending()
        brainJob?.cancel()
        SkylaVoice.interrupt()
        SkylaLog.add("WAKE", "wake detected")
        startConvo()
        feedback()
        startListeningUi()
        if (useGoogle()) {
            engine.pause()
            startGoogle()
            return
        }
        wakePrompted = false
    }

    private fun startConvo() {
        if (!inConvo) {
            val pm = getSystemService(PowerManager::class.java)
            convoScreenWasOff = pm?.isInteractive == false
            SkylaLog.add("CONVO", "start" + if (convoScreenWasOff) " (screen was off)" else "")
        }
        inConvo = true
        if (com.skyla.assistant.ui.UnlockGate.needsUnlock(this)) com.skyla.assistant.ui.LockHud.show(this)
    }

    private fun endConvo(myTurn: Int, delayMs: Long, why: String) {
        if (!inConvo) {
            handler.postDelayed({ if (myTurn == turn) goIdle() }, delayMs)
            return
        }
        inConvo = false
        SkylaLog.add("CONVO", "end ($why)")
        val relock = convoScreenWasOff
        handler.postDelayed({
            if (myTurn != turn) return@postDelayed
            goIdle()
            val km = getSystemService(android.app.KeyguardManager::class.java)

            com.skyla.assistant.ui.LockHud.close()
            if (relock && km?.isKeyguardLocked == true) {
                handler.postDelayed(relockScreen@{
                    if (myTurn != turn || !km.isKeyguardLocked) return@relockScreen
                    if (Actions.dryRun) SkylaLog.add("DRYRUN", "would turn the screen back off")
                    if (!inConvo && Build.VERSION.SDK_INT >= 28 && !com.skyla.assistant.actions.Actions.dryRun) {
                        com.skyla.assistant.access.SkylaAccessibilityService.instance?.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                        SkylaLog.add("CONVO", "screen back off")
                    }
                }, 700)
            }
        }, delayMs)
    }

    private val dismissal = Regex(
        "^((ok(ay)?|alright|all right|cool|great|nice|perfect|good|awesome|thanks?( you)?( so much| a lot)?|thank you( so much| very much)?|that'?s (all|it|everything|enough|all for now)|that will be all|bye( bye)?|goodbye|good bye|see (you|ya)( later)?|never ?mind|nothing( else)?|no(pe)?( thanks?| thank you)?|i'?m (done|good|fine)|all done|we'?re done|done|end|skyla|skyler)[ ,.!?]*(and )?)+$"
    )

    private fun beginCommand(quiet: Boolean = false) {
        turn++
        brainJob?.cancel()
        SkylaVoice.interrupt()
        stt.abort()
        if (!quiet) feedback()
        startListeningUi()
        if (useGoogle()) {
            engine.pause()
            val listeningTurn = turn
            handler.postDelayed({ if (turn == listeningTurn) startGoogle() }, 60)
        } else {
            engine.listenForCommand(Brain.hasPending())
        }
    }

    private fun startGoogle() {
        val myTurn = turn
        stt.listen(
            requireFinal = Brain.hasPending(),
            onPartial = { SkylaState.heard(it) },
            onResult = { r ->
                if (myTurn != turn) return@listen
                when {
                    r == null -> {
                        SkylaLog.add("STT", "google unavailable, switching to offline engine")
                        engine.listenForCommand(Brain.hasPending())
                    }
                    r.isBlank() && !Brain.hasPending() -> {
                        SkylaState.reply("")
                        endConvo(myTurn, 0, "silence")
                    }
                    else -> handleText(if (Brain.hasPending()) r else CommandParser.stripWake(r).ifBlank { r })
                }
            }
        )
    }

    override fun onPartial(text: String) {
        if (SkylaState.status.value.mode == Mode.LISTENING) SkylaState.heard(text)
    }

    override fun onFinal(text: String, fromWake: Boolean) {
        val cmd = if (fromWake && !Brain.hasPending()) CommandParser.stripWake(text) else text
        if (cmd.isBlank()) {
            if (Brain.hasPending()) {
                handleText("")
                return
            }
            if (fromWake && !wakePrompted && inConvo) {
                wakePrompted = true
                val myTurn = turn
                val hi = Persona.wakeReply()
                SkylaState.reply(hi)
                SkylaState.set(Mode.SPEAKING)
                SkylaLog.add("CONVO", "prompted, listening")
                SkylaVoice.speak(this, hi) { if (myTurn == turn) beginCommand(quiet = true) }
                return
            }
            SkylaState.reply("")
            endConvo(turn, 0, "silence")
            return
        }
        handleText(cmd)
    }

    override fun onEngineError(message: String) {
        SkylaState.error(message)
        if (SkylaState.status.value.mode == Mode.LISTENING) {
            cancelSession()
        } else if (engine.phase == ListenEngine.Phase.PAUSED && SkylaState.status.value.mode == Mode.WAKE) {
            SkylaState.set(Mode.SLEEPING)
            holdWakeLock(false)
        }
    }

    private var thinkStart = 0L


    private fun handleText(raw: String) {
        if (VoiceEnrollment.active) return
        Actions.cancelDeferred()
        turn++
        val myTurn = turn
        thinkStart = System.currentTimeMillis()
        brainJob?.cancel()
        stt.abort()
        SkylaVoice.interrupt()
        engine.pause()
        SkylaState.heard(raw)
        SkylaState.set(Mode.THINKING)
        overlay?.show()
        val low = raw.lowercase().trim().replace(Regex("^(hey |ok |okay )?(skyla|skyler)[, ]*"), "").trim()
        if (inConvo && !Brain.hasPending() && low.isNotEmpty() && dismissal.matches(low)) {
            SkylaLog.add("CONVO", "dismissed")
            respond(Reply(Persona.bye(low.contains("thank"))), myTurn)
            return
        }
        val followUp = Brain.takePending()
        if (followUp !is com.skyla.assistant.brain.Pending.AgentConfirm) {
            com.skyla.assistant.actions.AppAgent.stop()
        }
        val startedLocked = UnlockGate.needsUnlock(this)
        brainJob = lifecycleScope.launch {
            val reply = withTimeoutOrNull(15_000) {
                withContext(Dispatchers.Default) {
                    Brain.handle(this@SkylaService, raw, followUp) { isActive && turn == myTurn }
                }
            } ?: Reply("Sorry, that took too long. Try again?").also { SkylaLog.add("BRAIN", "timed out") }
            if (myTurn != turn) return@launch
            if (!startedLocked && UnlockGate.needsUnlock(this@SkylaService)) {
                cancelSession()
                return@launch
            }
            reply.pending?.let { Brain.setPending(it) }
            respond(reply, myTurn)
        }
    }

    private fun respond(reply: Reply, myTurn: Int) {
        SkylaLog.add("TIMING", "understood and acted in ${System.currentTimeMillis() - thinkStart} ms")
        SkylaState.reply(reply.say)
        if (reply.say.isBlank()) {
            after(reply, myTurn)
            return
        }
        SkylaState.set(Mode.SPEAKING)
        engine.pause()
        SkylaVoice.speak(this, reply.say) {
            if (myTurn == turn) after(reply, myTurn)
        }
    }

    private fun runPost(reply: Reply) {
        val post = reply.post ?: return
        if (UnlockGate.needsUnlock(this)) return
        try {
            post.invoke()
        } catch (t: Throwable) {
            SkylaLog.error("ACTION", t)
        }
    }

    private fun after(reply: Reply, myTurn: Int) {
        runPost(reply)
        // Only a direct question (missing details, approval or a wake-only prompt)
        // may open another command window. All completed tasks return to standby.
        if (reply.expectReply) {
            handler.postDelayed({ if (myTurn == turn) beginCommand(quiet = true) }, 120)
            return
        }
        if (Brain.lastCommand() == com.skyla.assistant.brain.Cmd.Control("wake_off")) refreshNotification()
        endConvo(myTurn, if (reply.post != null) 500L else 0L, "turn complete")
    }

    private fun speakOnly(text: String) {
        ArmourAudio.release()
        stt.abort()
        turn++
        val myTurn = turn
        brainJob?.cancel()
        SkylaVoice.interrupt()
        engine.pause()
        SkylaState.reply(text)
        SkylaState.set(Mode.SPEAKING)
        overlay?.show()
        SkylaVoice.speak(this, text) { if (myTurn == turn) goIdle() }
    }

    private fun watchNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        SkylaState.online(Net.isOnline(this))
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                handler.postDelayed({ SkylaState.online(Net.isOnline(this@SkylaService)) }, 1500)
            }

            override fun onLost(network: Network) {
                handler.postDelayed({ SkylaState.online(Net.isOnline(this@SkylaService)) }, 500)
            }
        }
        try {
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        ArmourAudio.release()
        VoiceEnrollment.cancel()
        turn++
        Brain.clearPending()
        Actions.cancelDeferred()
        com.skyla.assistant.actions.AppAgent.stop()
        running = false
        handler.removeCallbacksAndMessages(null)
        brainJob?.cancel()
        stt.abort()
        engine.stop()
        SkylaVoice.stop()
        overlay?.release()
        tone?.release()
        holdWakeLock(false)
        try {
            unregisterReceiver(unlockReceiver)
        } catch (_: Throwable) {
        }
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Throwable) {
        }
        netCallback?.let {
            try {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it)
            } catch (_: Throwable) {
            }
        }
        SkylaLog.add("SERVICE", "stopped")
        SkylaState.set(Mode.OFF)
        super.onDestroy()
    }
}
