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
import com.skyla.assistant.service.SkylaService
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
        HushAlarms.refresh(context)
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
        val nm = context.getSystemService(NotificationManager::class.java)
        if (intent.action == TAKEN) {
            com.skyla.assistant.brain.Medicines.take(Calendar.getInstance())
            nm?.cancel(MEDICINE)
            PlannerAlarms.schedule(context)
            return
        }
        val over = intent.getStringExtra("text").orEmpty().lines().any { it.startsWith(HomeBook.OVER) } && Prefs.focusUntil > 0L
        val raw = intent.getStringExtra("text").orEmpty().lines().mapNotNull { if (!it.startsWith(HomeBook.OVER)) it else if (over) "${HomeBook.OVER} ${HomeBook.result()}" else null }.joinToString("\n")
        if (over) Prefs.focusUntil = 0L
        val text = raw.lines().joinToString("\n") { com.skyla.assistant.voice.UrduVoice.show(it) }
        val may = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val medicine = raw.lines().any { it.startsWith("Medicine time") || it.startsWith("Did you take") }
        val wake = raw.lines().any { it.startsWith("Wake up for sehri") }
        if (text.isNotBlank() && may) {
            val report = raw.startsWith(HomeBook.REPORT)
            val bill = raw.lines().any { " bill" in it && ("last day" in it || "due in two days" in it) }
            val screen = if (report) com.skyla.assistant.ui.ReportActivity::class.java else if (bill) com.skyla.assistant.ui.BillActivity::class.java else HomeActivity::class.java
            val open = PendingIntent.getActivity(context, if (report) 21 else if (bill) 22 else 0, Intent(context, screen), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(context, if (wake) Notifs.CH_WAKE else Notifs.CH_REMIND)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle(text.lineSequence().first())
                .setContentText(text.lineSequence().drop(1).joinToString(" "))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(if (wake) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
            if (medicine) n.addAction(0, "Le li ✓", PendingIntent.getBroadcast(context, MEDICINE, Intent(context, PlannerReceiver::class.java).setAction(TAKEN), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            if (wake) n.setTimeoutAfter(4 * 60_000L)
            val built = n.build()
            if (wake) built.flags = built.flags or android.app.Notification.FLAG_INSISTENT
            nm?.notify(if (medicine) MEDICINE else (System.currentTimeMillis() % 1_000_000L).toInt() + 100_000, built)
        }
        if (SkylaService.running && (medicine && (Prefs.easyMode || !com.skyla.assistant.ui.UnlockGate.needsUnlock(context)) || raw.lines().any { it.startsWith("Sehri ends") || it.startsWith("It's iftar") || it.startsWith(HomeBook.OVER) }))
            SkylaService.send(context, SkylaService.ACTION_CARE, raw.replace("\n", " "))
        PlannerAlarms.schedule(context)
    }

    companion object {
        private const val TAKEN = "com.skyla.MEDICINE_TAKEN"
        private const val MEDICINE = 77_002
    }
}
