package com.skyla.assistant.access

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class NoteItem(val app: String, val title: String, val text: String, val time: Long)

class SkylaNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile var instance: SkylaNotificationListener? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, SkylaNotificationListener::class.java).flattenToString()
            return flat.split(':').any { it.equals(me, true) }
        }

        fun nowPlaying(context: Context): String? {
            return try {
                val msm = context.getSystemService(MediaSessionManager::class.java) ?: return null
                val sessions = msm.getActiveSessions(ComponentName(context, SkylaNotificationListener::class.java))
                val c = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull() ?: return null
                val md = c.metadata ?: return null
                val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return null
                val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                if (artist.isNullOrBlank()) title else "$title by $artist"
            } catch (_: Throwable) {
                null
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

    fun recent(limit: Int = 6): List<NoteItem> {
        val pm = packageManager
        val all: Array<StatusBarNotification> = try {
            activeNotifications ?: emptyArray()
        } catch (_: Throwable) {
            emptyArray()
        }
        return all.asSequence()
            .filter { it.packageName != packageName && !it.isOngoing }
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .mapNotNull { sbn ->
                val ex = sbn.notification.extras
                val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val app = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                } catch (_: Throwable) {
                    sbn.packageName
                }
                NoteItem(app, title, text, sbn.postTime)
            }
            .sortedByDescending { it.time }
            .take(limit)
            .toList()
    }

    fun clearAll() {
        try {
            cancelAllNotifications()
        } catch (_: Throwable) {
        }
    }
}
