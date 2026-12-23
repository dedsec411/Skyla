package com.skyla.assistant.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.skyla.assistant.R

object Armour {
    fun listenRequested(ctx: Context) {
        if (!com.skyla.assistant.BuildConfig.DEBUG) return
        android.util.Log.i("SkylaArmour", "listen_requested")
        if (android.os.Build.VERSION.SDK_INT >= 31) runCatching {
            val audio = ctx.getSystemService(android.media.AudioManager::class.java) ?: return
            val types = audio.availableCommunicationDevices.map { it.type }.sorted()
            android.util.Log.i("SkylaArmour", "available_types=$types selected_type=${audio.communicationDevice?.type}")
        }
    }

    internal fun shareable(kind: String, text: String, enabled: Boolean) =
        enabled && text.isNotBlank() && kind in setOf("time", "date", "battery")

    private const val CHANNEL = "armour_status_v1"
    private const val ID = 8715
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("armour", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("status", false)
    fun enable(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("status", value).apply()
        if (!value) ctx.getSystemService(NotificationManager::class.java)?.cancel("armour", ID)
    }
    fun status(ctx: Context, kind: String, text: String) {
        if (shareable(kind, text, enabled(ctx))) {
            post(ctx, text)
        }
    }
    fun test(ctx: Context) = post(ctx, "Watch test · 42")
    private fun post(ctx: Context, text: String): String {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return "Notifications unavailable"
        return try {
            if (!nm.areNotificationsEnabled()) return "Enable Skyla notifications in Android settings"
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Armour status", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            })
            if (nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE)
                return "Enable the Armour status channel in Android settings"
            val note = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_skyla_core)
                .setContentTitle("Skyla")
                .setContentText(text.take(120))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setTimeoutAfter(60000L)
                .setAutoCancel(true)
                .build()
            nm.notify("armour", ID, note)
            if (com.skyla.assistant.BuildConfig.DEBUG) android.util.Log.i("SkylaArmour", "notification_posted")
            "Posted on phone. Check the watch."
        } catch (e: RuntimeException) {
            "Could not post notification: " + e.javaClass.simpleName
        }
    }
}
