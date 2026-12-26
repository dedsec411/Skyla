package com.skyla.assistant.access

import android.app.Notification
import android.content.Context
import android.media.AudioManager
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.skyla.assistant.brain.CallTalk
import com.skyla.assistant.brain.Fraud
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.service.SkylaService

object ScamWatch {
    private val apps = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "org.telegram.messenger", "com.facebook.orca")
    private val seen = LinkedHashSet<Int>()

    fun handles(ctx: Context, pkg: String) = pkg in apps || pkg == runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()

    fun texts(sbn: StatusBarNotification): Pair<String, List<String>>? {
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || sbn.isOngoing || n.category == Notification.CATEGORY_CALL) return null
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style != null && style.messages.isNotEmpty()) {
            val me = style.user.name?.toString()
            val group = style.isGroupConversation
            val list = style.messages.filter { it.person != null && (me.isNullOrBlank() || it.person?.name?.toString() != me) }.takeLast(4)
            val who = if (group) list.lastOrNull()?.person?.name?.toString().orEmpty().ifBlank { title } else title.ifBlank { list.lastOrNull()?.person?.name?.toString().orEmpty() }
            return who to list.mapNotNull { it.text?.toString() }
        }
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        return if (text.isBlank()) null else title to listOf(text)
    }

    private fun first(who: String, text: String): Boolean = synchronized(seen) {
        val k = 31 * who.hashCode() + text.hashCode()
        if (!seen.add(k)) return false
        if (seen.size > 300) seen.remove(seen.first())
        true
    }

    fun look(ctx: Context, sbn: StatusBarNotification) {
        if (!Prefs.scamGuard || !handles(ctx, sbn.packageName)) return
        val (who, list) = texts(sbn) ?: return
        if (System.currentTimeMillis() - sbn.postTime > 10 * 60_000L) return
        val onCall = ctx.getSystemService(AudioManager::class.java)?.mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }
        for (t in list) {
            if (!first(who, t)) continue
            val v = Fraud.check(who, t)
            if (v.bad) {
                val kind = v.kind!!
                SkylaLog.add("SCAM", "warned about a message, ${kind.name.lowercase()}, score ${v.score}")
                Notifs.scam(ctx, "Hoshiyar! Fraud lag raha hai", "${CallTalk.caller(who).let { if (it == "An unknown number") "Anjaan number" else it }}: ${kind.roman}")
                if (SkylaService.running) SkylaService.send(ctx, SkylaService.ACTION_CARE, "Careful! A new message looks like a scam. ${kind.why}")
                return
            }
            if (onCall && Fraud.isCode(t)) {
                SkylaLog.add("SCAM", "a code came during a call")
                Notifs.scam(ctx, "Call par ye code kisi ko na batayein", "Bank wale kabhi call par code nahi maangte. Koi maange to call kaat dein.")
                return
            }
        }
    }

    fun latest(): Pair<String, String>? = SkylaNotificationListener.instance?.let { l ->
        (runCatching { l.activeNotifications }.getOrNull() ?: emptyArray()).filter { handles(l, it.packageName) }.sortedByDescending { it.postTime }.firstNotNullOfOrNull { s -> texts(s)?.let { (w, t) -> t.lastOrNull()?.let { w to it } } }
    }

    fun remoteOpened(ctx: Context, pkg: String) {
        if (!Prefs.scamGuard || pkg !in Fraud.remoteApps) return
        val mode = ctx.getSystemService(AudioManager::class.java)?.mode
        if (mode != AudioManager.MODE_IN_CALL && mode != AudioManager.MODE_IN_COMMUNICATION) return
        if (!first(pkg, "${System.currentTimeMillis() / 600_000L}")) return
        Notifs.scam(ctx, "Ruk jayein! Ye app mat kholein", "Is app se call karne wala aap ka phone chala sakta hai. Call kaat dein.")
    }
}
