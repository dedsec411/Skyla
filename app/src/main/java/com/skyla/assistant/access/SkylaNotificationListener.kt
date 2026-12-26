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
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService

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
        for (c in chats()) seen[c.key] = c.time
    }

    private val seen = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val waiting = HashMap<String, Runnable>()
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "skyla-scam").apply { isDaemon = true } }

    fun chats(): List<Chat> = try {
        (activeNotifications ?: emptyArray()).mapNotNull { runCatching { ChatInbox.read(it) }.getOrNull() }
    } catch (_: Throwable) {
        emptyList()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        com.skyla.assistant.actions.Watchman.quiet(4000)
        if (Prefs.scamGuard && sbn.packageName != packageName) worker.execute { runCatching { ScamWatch.look(this, sbn) } }
        if (sbn.notification.category == Notification.CATEGORY_CALL && (Prefs.bikeMode || Prefs.callHelp != "off")) caller(sbn)
        if (!ChatInbox.handles(sbn.packageName)) return
        val chat = runCatching { ChatInbox.read(sbn) }.getOrNull() ?: return
        val fresh = chat.time > (seen[chat.key] ?: 0L)
        seen[chat.key] = maxOf(chat.time, seen[chat.key] ?: 0L)
        if (!fresh || (Prefs.announceChats == "off" && !Prefs.bikeMode) || (chat.group && !Prefs.announceGroups)) return
        val rank = Ranking()
        if (rankingMap.getRanking(sbn.key, rank) && (!rank.matchesInterruptionFilter() || rank.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT)) return
        waiting.remove(chat.key)?.let { main.removeCallbacks(it) }
        val go = Runnable {
            waiting.remove(chat.key)
            if (SkylaService.running) SkylaService.send(this, SkylaService.ACTION_CHAT, chat.key)
        }
        waiting[chat.key] = go
        main.postDelayed(go, 2500)
    }

    private var lastCaller = ""
    private var lastCallerAt = 0L

    private fun caller(sbn: StatusBarNotification) {
        val r = CallDesk.read(this, sbn) ?: return
        val now = System.currentTimeMillis()
        if (CallDesk.ring?.key == r.key || r.who == lastCaller && now - lastCallerAt < 45_000L) return
        lastCaller = r.who
        lastCallerAt = now
        CallDesk.ring = r
        if (SkylaService.running) SkylaService.send(this, SkylaService.ACTION_RING)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (CallDesk.ring?.key == sbn.key) {
            CallDesk.ring = null
            lastCallerAt = 0L
            if (SkylaService.running) SkylaService.send(this, SkylaService.ACTION_RING_OVER)
        }
        waiting.remove(sbn.key)?.let { main.removeCallbacks(it) }
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

    fun missedCalls(): List<String> = try {
        (activeNotifications ?: emptyArray()).filter { sbn ->
            val n = sbn.notification
            val words = "${n.extras.getCharSequence(Notification.EXTRA_TITLE)} ${n.extras.getCharSequence(Notification.EXTRA_TEXT)}"
            n.flags and Notification.FLAG_GROUP_SUMMARY == 0 && (n.category == "missed_call" || words.contains("missed", true) && words.contains("call", true))
        }.map { sbn ->
            val title = sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = sbn.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            com.skyla.assistant.brain.ChatTalk.speakable(if (title.contains("missed", true)) text else title, 40)
        }
    } catch (_: Throwable) {
        emptyList()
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
