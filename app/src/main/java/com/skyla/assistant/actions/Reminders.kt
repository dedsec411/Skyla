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
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.HomeActivity
import org.json.JSONArray
import org.json.JSONObject

data class ReminderItem(val id: Int, val text: String, val at: Long)

object Reminders {
    private val testItems = mutableListOf<ReminderItem>()

    fun list(): List<ReminderItem> {
        if (Actions.dryRun) return synchronized(testItems) { testItems.sortedBy { it.at } }
        val arr = JSONArray(Prefs.remindersJson)
        val out = mutableListOf<ReminderItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(ReminderItem(o.getInt("id"), o.getString("text"), o.getLong("at")))
        }
        return out.sortedBy { it.at }
    }

    private fun save(items: List<ReminderItem>) {
        if (Actions.dryRun) {
            synchronized(testItems) {
                testItems.clear()
                testItems.addAll(items)
            }
            return
        }
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text).put("at", it.at)) }
        Prefs.remindersJson = arr.toString()
    }

    fun add(context: Context, text: String, at: Long): ReminderItem {
        val id = (System.currentTimeMillis() % 1_000_000_000L).toInt()
        val item = ReminderItem(id, text, at)
        save(list().filter { it.at > System.currentTimeMillis() - 60_000 } + item)
        if (!Actions.dryRun) schedule(context, item)
        return item
    }

    fun remove(id: Int) {
        save(list().filter { it.id != id })
    }

    fun cancel(context: Context, id: Int, text: String): Boolean {
        val item = upcoming().singleOrNull { it.id == id && it.text == text } ?: return false
        if (!Actions.dryRun) context.getSystemService(AlarmManager::class.java)?.cancel(pi(context, item))
        remove(id)
        return true
    }

    fun clear(context: Context) {
        if (Actions.dryRun) {
            save(emptyList())
            return
        }
        val am = context.getSystemService(AlarmManager::class.java)
        list().forEach { am?.cancel(pi(context, it)) }
        save(emptyList())
    }

    fun upcoming(): List<ReminderItem> = list().filter { it.at > System.currentTimeMillis() }

    private fun pi(context: Context, item: ReminderItem): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("id", item.id)
            putExtra("text", item.text)
        }
        return PendingIntent.getBroadcast(context, item.id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(context: Context, item: ReminderItem) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val p = pi(context, item)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.at, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.at, p)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.at, p)
        }
    }

    fun rescheduleAll(context: Context) {
        upcoming().forEach { schedule(context, it) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val text = intent.getStringExtra("text") ?: "something"
        Reminders.remove(id)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, HomeActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, Notifs.CH_REMIND)
            .setSmallIcon(R.drawable.ic_skyla_core)
            .setContentTitle("Skyla reminder")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        val canPost = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canPost) context.getSystemService(NotificationManager::class.java)?.notify(id, n)
        if (SkylaService.running && !com.skyla.assistant.ui.UnlockGate.needsUnlock(context)) {
            SkylaService.send(context, SkylaService.ACTION_SAY, "Hey! Just reminding you: $text")
        }
    }
}

object Notes {
    private val testNotes = mutableListOf<Pair<Long, String>>()

    fun list(): List<Pair<Long, String>> {
        if (Actions.dryRun) return synchronized(testNotes) { testNotes.toList() }
        val arr = JSONArray(Prefs.notesJson)
        return (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.getLong("t") to o.getString("s") } }
    }

    fun add(text: String) {
        if (Actions.dryRun) {
            synchronized(testNotes) { testNotes.add(System.currentTimeMillis() to text) }
            return
        }
        val arr = JSONArray(Prefs.notesJson)
        arr.put(JSONObject().put("t", System.currentTimeMillis()).put("s", text))
        Prefs.notesJson = arr.toString()
    }

    fun clear() {
        if (Actions.dryRun) {
            synchronized(testNotes) { testNotes.clear() }
            return
        }
        Prefs.notesJson = "[]"
    }
}
