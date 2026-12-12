package com.skyla.assistant.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifs {
    const val CH_LISTEN = "skyla_listen"
    const val CH_REMIND = "skyla_remind"
    const val ID_SERVICE = 7001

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
    }
}
