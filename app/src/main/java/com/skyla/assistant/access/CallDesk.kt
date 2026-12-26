package com.skyla.assistant.access

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.skyla.assistant.brain.CallTalk
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog

object CallDesk {
    class Ring(val key: String, val pkg: String, val who: String, internal val answer: PendingIntent?, internal val decline: PendingIntent?)

    @Volatile var ring: Ring? = null

    private val yes = Regex("^(answer|accept|pick up|receive|جواب.*|قبول.*|uthayein)( call)?$", RegexOption.IGNORE_CASE)
    private val no = Regex("^(decline|reject|hang up|end|dismiss|ignore|مسترد.*|رد.*)( call)?$", RegexOption.IGNORE_CASE)

    private fun mode(ctx: Context) = ctx.getSystemService(AudioManager::class.java)?.mode

    @Suppress("DEPRECATION")
    fun read(ctx: Context, sbn: StatusBarNotification): Ring? {
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_CALL) return null
        val up = n.actions?.firstOrNull { yes.matches(it.title?.toString()?.trim().orEmpty()) }?.actionIntent ?: runCatching { n.extras.getParcelable<PendingIntent>("android.answerIntent") }.getOrNull()
        val down = n.actions?.firstOrNull { no.matches(it.title?.toString()?.trim().orEmpty()) }?.actionIntent ?: runCatching { n.extras.getParcelable<PendingIntent>("android.declineIntent") }.getOrNull()
        if (mode(ctx) != AudioManager.MODE_RINGTONE && (up == null || down == null)) return null
        val m = mode(ctx)
        if (m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION) return null
        return Ring(sbn.key, sbn.packageName, CallTalk.caller(n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()), up, down)
    }

    private fun may(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
    private fun dialer(ctx: Context, r: Ring) = ctx.getSystemService(TelecomManager::class.java)?.let { t -> r.pkg == t.defaultDialerPackage || r.pkg == "com.samsung.android.incallui" || r.pkg == "com.android.incallui" || r.pkg == "com.android.server.telecom" } == true

    fun canAct(ctx: Context, r: Ring) = r.answer != null && r.decline != null || dialer(ctx, r) && may(ctx)

    private fun fire(ctx: Context, p: PendingIntent?): Boolean {
        if (p == null) return false
        return try {
            if (Build.VERSION.SDK_INT >= 34) p.send(ctx, 0, null, null, null, null, ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()) else p.send()
            true
        } catch (t: Throwable) {
            SkylaLog.error("CALL", t)
            false
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun answer(ctx: Context, r: Ring): Boolean {
        if (dialer(ctx, r) && may(ctx)) try {
            ctx.getSystemService(TelecomManager::class.java)!!.acceptRingingCall()
            return true
        } catch (t: Throwable) {
            SkylaLog.error("CALL", t)
        }
        return fire(ctx, r.answer)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun decline(ctx: Context, r: Ring): Boolean {
        if (dialer(ctx, r) && may(ctx) && Build.VERSION.SDK_INT >= 28) try {
            if (ctx.getSystemService(TelecomManager::class.java)!!.endCall()) return true
        } catch (t: Throwable) {
            SkylaLog.error("CALL", t)
        }
        return fire(ctx, r.decline)
    }

    fun softer(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val now = am.getStreamVolume(AudioManager.STREAM_RING)
        if (now < 2 || Prefs.ringVolumeOld >= 0) return
        Prefs.ringVolumeOld = now
        runCatching { am.setStreamVolume(AudioManager.STREAM_RING, 1, 0) }
    }

    fun restore(ctx: Context) {
        val old = Prefs.ringVolumeOld
        if (old < 0) return
        Prefs.ringVolumeOld = -1
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) runCatching { am.setStreamVolume(AudioManager.STREAM_RING, old, 0) }
    }
}
