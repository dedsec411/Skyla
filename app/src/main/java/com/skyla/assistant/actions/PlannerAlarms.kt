package com.skyla.assistant.actions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.skyla.assistant.R
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.ui.HomeActivity
import java.util.Calendar

object PlannerAlarms {
    private const val ID = 77001

    private fun pi(context: Context, text: String) = PendingIntent.getBroadcast(
        context, ID, Intent(context, PlannerReceiver::class.java).putExtra("text", text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(context: Context) {
        if (Actions.dryRun) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = Calendar.getInstance()
        val all = (Planner.alerts(now, Prefs.classLead) + DayBook.alerts(context, now)).sortedBy { it.at }
        val first = all.firstOrNull()
        if (first == null) {
            am.cancel(pi(context, ""))
            return
        }
        val text = all.filter { it.at - first.at < 60_000L }.joinToString("\n") { it.text }
        val p = pi(context, text)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, first.at, p) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, first.at, p)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, first.at, p)
        }
    }
}

class PlannerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text").orEmpty().lines().joinToString("\n") { com.skyla.assistant.voice.UrduVoice.show(it) }
        val may = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (text.isNotBlank() && may) {
            val open = PendingIntent.getActivity(context, 0, Intent(context, HomeActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(context, Notifs.CH_REMIND)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle(text.lineSequence().first())
                .setContentText(text.lineSequence().drop(1).joinToString(" "))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            context.getSystemService(NotificationManager::class.java)?.notify((System.currentTimeMillis() % 1_000_000L).toInt() + 100_000, n)
        }
        PlannerAlarms.schedule(context)
    }
}
