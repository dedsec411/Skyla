package com.skyla.assistant.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.skyla.assistant.R

object Notifs {
    const val CH_LISTEN = "skyla_listen"
    const val CH_REMIND = "skyla_remind"
    const val CH_WAKE = "skyla_wake"
    const val CH_SCAM = "skyla_scam"
    const val ID_SERVICE = 7001
    private const val ID_ASLEEP = 7002
    private const val ID_CONTROL = 7003

    fun appControl(context: Context, lost: Boolean) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (!lost) return nm.cancel(ID_CONTROL)
            val open = PendingIntent.getActivity(context, 10, Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val text = "Android turned off Skyla's accessibility access. Without it I can't work inside other apps, and the lock screen may not open. Tap, then turn Skyla on."
            nm.notify(ID_CONTROL, NotificationCompat.Builder(context, CH_REMIND)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle("App control is off")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        } catch (_: Throwable) {
        }
    }

    private const val ID_PEHRA = 7004
    private const val ID_SCAM = 7100
    private var scams = 0

    private fun card(context: Context, id: Int, channel: String, title: String, text: String, tap: Intent, stay: Boolean = false) {
        try {
            val open = PendingIntent.getActivity(context, id, tap.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            context.getSystemService(NotificationManager::class.java)?.notify(id, NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(if (channel == CH_LISTEN) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open)
                .setOngoing(stay)
                .setAutoCancel(!stay)
                .build())
        } catch (_: Throwable) {
        }
    }

    fun pehra(context: Context, title: String, text: String, stay: Boolean = false) =
        card(context, ID_PEHRA, if (stay) CH_LISTEN else CH_REMIND, title, text, Intent(context, com.skyla.assistant.ui.HomeActivity::class.java), stay)

    fun pehraOff(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID_PEHRA)
    }

    fun news(context: Context) =
        card(context, 7005, CH_REMIND, "Skyla 6.0 is here", "Try: \"Skyla, kahan ho?\", \"pehra do\", \"ammi report\", \"party mode\" or \"8 baje tak parhna hai\". Fraud guard and hands-free calls are off until you turn them on. Tap to see them.", Intent(context, com.skyla.assistant.ui.SettingsActivity::class.java))

    fun scam(context: Context, title: String, text: String) =
        card(context, ID_SCAM + scams++ % 5, CH_SCAM, title, text, Intent(context, com.skyla.assistant.ui.HomeActivity::class.java))

    fun asleep(context: Context) {
        try {
            val open = PendingIntent.getActivity(context, 9, Intent(context, com.skyla.assistant.ui.HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            context.getSystemService(NotificationManager::class.java)?.notify(ID_ASLEEP, NotificationCompat.Builder(context, CH_REMIND)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle("Skyla stopped listening")
                .setContentText("Android closed me in the background. Tap to wake me up.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        } catch (_: Throwable) {
        }
    }

    fun awake(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID_ASLEEP)
    }

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val listen = NotificationChannel(CH_LISTEN, "Skyla listening", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows while Skyla is ready for \"Skyla\""
            setShowBadge(false)
        }
        val remind = NotificationChannel(CH_REMIND, "Skyla reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Reminders you asked Skyla to set"
            enableVibration(true)
        }
        nm.createNotificationChannel(listen)
        nm.createNotificationChannel(remind)
        nm.createNotificationChannel(NotificationChannel(CH_SCAM, "Fraud warnings", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a message looks like a scam"
            enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_WAKE, "Sehri alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rings to wake you for sehri"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 700, 400, 700, 400, 700)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setSound(
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
        })
    }
}
