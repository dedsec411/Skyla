package com.skyla.assistant.actions

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import com.skyla.assistant.brain.Hush
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import java.util.Calendar

object HushAlarms {
    private const val ID = 77011

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, ID, Intent(ctx, HushReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun windows(ctx: Context, now: Calendar): List<Hush.Window> {
        val (lat, lng) = DayBook.place(ctx) ?: return emptyList()
        return Hush.windows(lat, lng, now, Hush.read(Prefs.hushAfter), Prefs.hushMinutes, Prefs.asrHanafi)
    }

    fun refresh(ctx: Context) {
        if (Actions.dryRun) return
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val now = Calendar.getInstance()
        val w = if (Prefs.namazHush) windows(ctx, now) else emptyList()
        val inside = Hush.inside(w, now.timeInMillis)
        if (inside != null) quiet(ctx, inside.name) else loud(ctx)
        val edge = Hush.edge(w, now.timeInMillis)
        if (edge == null) {
            am.cancel(pi(ctx))
            return
        }
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, edge, pi(ctx)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, edge, pi(ctx))
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, edge, pi(ctx))
        }
    }

    private fun quiet(ctx: Context, name: String) {
        if (Prefs.hushOld >= 0) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val old = am.ringerMode
        val may = ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        val want = if (Prefs.hushSilent && may) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
        if (old == AudioManager.RINGER_MODE_SILENT || old == want) return
        try {
            am.ringerMode = want
            Prefs.hushOld = old
            Prefs.hushSet = am.ringerMode
            SkylaLog.add("NAMAZ", "phone quiet for $name")
        } catch (t: Throwable) {
            SkylaLog.error("NAMAZ", t)
        }
    }

    private fun loud(ctx: Context) {
        val old = Prefs.hushOld
        if (old < 0) return
        Prefs.hushOld = -1
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        if (am.ringerMode != Prefs.hushSet) return
        try {
            am.ringerMode = old
            SkylaLog.add("NAMAZ", "ringer back")
        } catch (t: Throwable) {
            SkylaLog.error("NAMAZ", t)
        }
    }
}

class HushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = HushAlarms.refresh(context)
}
