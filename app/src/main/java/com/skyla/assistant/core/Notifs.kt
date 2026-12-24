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
    const val ID_SERVICE = 7001
    private const val ID_ASLEEP = 7002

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
