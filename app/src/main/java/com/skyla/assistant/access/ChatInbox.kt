package com.skyla.assistant.access

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.skyla.assistant.brain.ChatTalk
import com.skyla.assistant.brain.NameBook
import com.skyla.assistant.brain.SoundMatch

class Chat(val key: String, val title: String, val group: Boolean, val lines: List<Pair<String, String>>, val time: Long, internal val reply: Notification.Action?) {
    fun script() = ChatTalk.script(title, group, lines)
}

object ChatInbox {
    private val apps = setOf("com.whatsapp", "com.whatsapp.w4b")
    @Volatile var lastKey: String? = null
    @Volatile var lastAt = 0L

    fun handles(pkg: String) = pkg in apps

    internal fun read(sbn: StatusBarNotification): Chat? {
        if (!handles(sbn.packageName)) return null
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || sbn.isOngoing || n.category == Notification.CATEGORY_CALL) return null
        val action = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val rawTitle = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if (style != null && style.messages.isNotEmpty()) {
            val me = style.user.name?.toString()
            val group = style.isGroupConversation
            val title = ChatTalk.title(if (group) style.conversationTitle?.toString() ?: rawTitle else rawTitle.ifBlank { style.messages.last().person?.name?.toString().orEmpty() })
            val fresh = style.messages.takeLastWhile { m -> m.person != null && (m.person?.name?.toString() != me || me.isNullOrBlank()) }
            if (title.isBlank() || fresh.isEmpty()) return null
            return Chat(sbn.key, title, group, fresh.map { (it.person?.name?.toString() ?: title) to it.text?.toString().orEmpty() }, fresh.last().timestamp, action)
        }
        if (action == null) return null
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (rawTitle.isBlank() || text.isBlank()) return null
        return Chat(sbn.key, ChatTalk.title(rawTitle), false, listOf(rawTitle to text), sbn.postTime, action)
    }

    fun all(): List<Chat> = SkylaNotificationListener.instance?.chats().orEmpty().sortedByDescending { it.time }

    fun byKey(key: String): Chat? = all().firstOrNull { it.key == key }

    fun find(who: String): Chat? {
        val ranked = all().map { it to maxOf(SoundMatch.name(who, it.title), NameBook.score(who, it.title)) }
        return ranked.filter { it.second >= 0.66f }.maxByOrNull { it.second }?.first
    }

    fun recent(): Chat? {
        val kept = lastKey?.takeIf { System.currentTimeMillis() - lastAt < 10 * 60_000L }?.let { byKey(it) }
        return kept ?: all().firstOrNull()
    }

    fun opened(chat: Chat) {
        lastKey = chat.key
        lastAt = System.currentTimeMillis()
    }

    fun send(context: Context, key: String, title: String, body: String): Boolean {
        val chat = byKey(key) ?: return false
        if (chat.title != title) return false
        val action = chat.reply ?: return false
        val inputs = action.remoteInputs ?: return false
        val intent = Intent()
        val results = Bundle()
        for (r in inputs) if (r.allowFreeFormInput) results.putCharSequence(r.resultKey, body)
        RemoteInput.addResultsToIntent(inputs, intent, results)
        return try {
            action.actionIntent.send(context, 0, intent)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }
}
