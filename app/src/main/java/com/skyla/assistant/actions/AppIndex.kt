package com.skyla.assistant.actions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony
import com.skyla.assistant.brain.NameBook
import com.skyla.assistant.brain.SoundMatch
import com.skyla.assistant.brain.Words
import com.skyla.assistant.core.Prefs

data class AppEntry(val label: String, val pkg: String, val activity: String) {
    val key: String get() = "$pkg/$activity"
    val component: ComponentName get() = ComponentName(pkg, activity)
}

object AppIndex {
    @Volatile private var cache: List<AppEntry> = emptyList()
    @Volatile private var loadedAt = 0L

    private val aliases = mapOf(
        "insta" to listOf("instagram"),
        "ig" to listOf("instagram"),
        "fb" to listOf("facebook"),
        "yt" to listOf("youtube"),
        "gallery" to listOf("gallery", "photos", "google photos"),
        "photos" to listOf("gallery", "photos", "google photos"),
        "pictures" to listOf("gallery", "photos"),
        "browser" to listOf("chrome", "samsung internet", "internet", "firefox", "brave", "opera"),
        "internet" to listOf("samsung internet", "chrome", "internet"),
        "dialer" to listOf("phone", "dialer"),
        "phone" to listOf("phone", "dialer"),
        "messages" to listOf("messages", "messaging", "sms"),
        "texts" to listOf("messages", "messaging"),
        "files" to listOf("my files", "files", "file manager"),
        "file manager" to listOf("my files", "files", "file manager"),
        "notes" to listOf("samsung notes", "notes", "keep notes", "google keep"),
        "play store" to listOf("play store", "google play store"),
        "store" to listOf("play store", "galaxy store"),
        "music" to listOf("youtube music", "spotify", "samsung music", "music"),
        "mail" to listOf("gmail", "email", "outlook"),
        "email" to listOf("gmail", "email", "outlook"),
        "clock" to listOf("clock", "alarm"),
        "alarm" to listOf("clock"),
        "calculator" to listOf("calculator"),
        "maps" to listOf("maps", "google maps"),
        "map" to listOf("maps", "google maps"),
        "calendar" to listOf("calendar", "google calendar", "samsung calendar"),
        "x" to listOf("x", "twitter"),
        "twitter" to listOf("x", "twitter"),
        "chat gpt" to listOf("chatgpt"),
        "tik tok" to listOf("tiktok"),
        "snap" to listOf("snapchat"),
        "settings" to listOf("settings"),
        "whatsapp business" to listOf("whatsapp business", "wa business"),
        "health" to listOf("samsung health", "health")
    )

    fun all(context: Context, force: Boolean = false): List<AppEntry> {
        val now = System.currentTimeMillis()
        if (!force && cache.isNotEmpty()) {
            if (now - loadedAt >= 30 * 60_000L && !refreshing) {
                refreshing = true
                Thread({
                    try {
                        val before = cache
                        all(context, force = true)
                        if (before != cache) _changes.value++
                    } catch (_: Throwable) {
                    } finally {
                        refreshing = false
                    }
                }, "skyla-apps").apply { priority = Thread.MIN_PRIORITY }.start()
            }
            return cache
        }
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
        cache = list.map {
            AppEntry(it.loadLabel(pm)?.toString() ?: it.activityInfo.packageName, it.activityInfo.packageName, it.activityInfo.name)
        }.filter { it.pkg != context.packageName || it.activity.endsWith("SetupActivity") }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
        loadedAt = now
        return cache
    }

    @Volatile private var refreshing = false

    private val liked = listOf("whatsapp", "instagram", "youtube", "tiktok", "snapchat", "facebook", "messenger", "chrome", "camera", "gallery", "gmail", "maps", "spotify", "netflix", "telegram", "daraz", "easypaisa", "jazzcash", "capcut", "calculator", "play store", "samsung notes", "linkedin", "x")

    fun popular(context: Context): List<String> {
        val apps = all(context)
        return liked.mapNotNull { l -> apps.firstOrNull { it.label.lowercase() == l }?.label }
    }

    private val _changes = kotlinx.coroutines.flow.MutableStateFlow(0)
    val changes: kotlinx.coroutines.flow.StateFlow<Int> = _changes

    fun invalidate() {
        loadedAt = 0
        _changes.value++
    }

    fun visible(context: Context): List<AppEntry> {
        val hidden = Prefs.hiddenApps
        return all(context).filter { it.key !in hidden && it.pkg !in hidden }
    }

    fun match(context: Context, query: String): AppEntry? = ranked(context, query)?.first

    fun ranked(context: Context, query: String): Pair<AppEntry, Float>? {
        val apps = all(context)
        val q = query.lowercase().trim().removePrefix("the ").removeSuffix(" app").trim()
        if (q.isBlank()) return null
        val qs = Words.squash(q)
        val candidates = mutableListOf(q)
        aliases[q]?.let { candidates.addAll(it) }
        var best: AppEntry? = null
        var bestScore = 0f
        for (app in apps) {
            val label = app.label.lowercase()
            val ls = Words.squash(label)
            if (ls.isEmpty()) continue
            var score = NameBook.score(q, "app:" + app.label)
            for ((idx, c) in candidates.withIndex()) {
                val cs = Words.squash(c)
                if (cs.isEmpty()) continue
                val bonus = if (idx == 0) 0f else -0.02f * idx
                val s = when {
                    ls == cs -> 1.0f
                    ls.startsWith(cs) && cs.length >= 3 -> 0.9f - (ls.length - cs.length) * 0.01f
                    cs.startsWith(ls) && ls.length >= 3 -> 0.86f
                    ls.contains(cs) && cs.length >= 4 -> 0.8f
                    else -> Words.similarity(ls, cs) * 0.95f
                } + bonus
                if (s > score) score = s
            }
            score = maxOf(score, SoundMatch.name(q, label))
            if (qs.contains(ls) && ls.length >= 4) score = maxOf(score, 0.82f)
            if (score > bestScore) {
                bestScore = score
                best = app
            }
        }
        return best?.takeIf { bestScore >= 0.62f }?.let { it to bestScore }
    }

    fun launchIntent(context: Context, app: AppEntry): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.component
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
    }

    fun defaultDock(context: Context): List<String> {
        val pm = context.packageManager
        val result = mutableListOf<String>()
        fun add(pkg: String?) {
            if (pkg == null || pkg == "android" || result.contains(pkg)) return
            if (pm.getLaunchIntentForPackage(pkg) != null) result.add(pkg)
        }
        add(pm.resolveActivity(Intent(Intent.ACTION_DIAL), 0)?.activityInfo?.packageName)
        add(Telephony.Sms.getDefaultSmsPackage(context))
        add("com.whatsapp")
        add(pm.resolveActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 0)?.activityInfo?.packageName)
        add(pm.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), 0)?.activityInfo?.packageName)
        add("com.google.android.youtube")
        listOf("com.sec.android.gallery3d", "com.google.android.apps.photos").forEach { add(it) }
        add("com.instagram.android")
        add("com.spotify.music")
        add("com.google.android.apps.youtube.music")
        add("com.sec.android.app.clockpackage")
        add("com.android.vending")
        add("com.android.settings")
        return result.take(10)
    }
}
