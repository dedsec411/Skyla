package com.skyla.assistant.access

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.Context
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.AppIndex
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Focus
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.FocusActivity

object FocusGuard {
    val on get() = Prefs.focusUntil > System.currentTimeMillis()
    val resting get() = Prefs.focusBreak > System.currentTimeMillis()

    fun left() = ((Prefs.focusUntil - System.currentTimeMillis() + 59_999L) / 60_000L).toInt().coerceAtLeast(0)

    @Suppress("DEPRECATION")
    fun tempting(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        return AppIndex.all(ctx).distinctBy { it.pkg }.filter { a ->
            val info = runCatching { pm.getApplicationInfo(a.pkg, 0) }.getOrNull()
            val game = info != null && (info.category == ApplicationInfo.CATEGORY_GAME || info.flags and ApplicationInfo.FLAG_IS_GAME != 0)
            Focus.tempts(a.pkg, game)
        }.map { it.pkg to it.label }.sortedBy { it.second.lowercase() }
    }

    fun blocked(ctx: Context): Set<String> = Prefs.focusApps.split(",").filter { it.isNotBlank() }.toSet().ifEmpty { tempting(ctx).map { it.first }.toSet() }.filter { Focus.mayBlock(it) }.toSet()

    @Volatile private var list: Set<String> = emptySet()
    private var shownAt = -10_000L

    fun start(ctx: Context, until: Long) {
        list = blocked(ctx)
        Prefs.focusFrom = System.currentTimeMillis()
        Prefs.focusCaught = 0
        Prefs.focusBreak = 0L
        Prefs.focusUntil = until
        PlannerAlarms.schedule(ctx)
        SkylaLog.add("FOCUS", "on for ${left()} minutes, ${list.size} apps blocked")
    }

    fun rest(ctx: Context, minutes: Int) {
        Prefs.focusBreak = System.currentTimeMillis() + minutes * 60_000L
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val a = SkylaAccessibilityService.instance ?: return@postDelayed
            if (on && !resting) seen(a, a.currentPackage())
        }, minutes * 60_000L + 1000L)
    }

    fun stop(ctx: Context) {
        Prefs.focusUntil = 0L
        Prefs.focusBreak = 0L
        PlannerAlarms.schedule(ctx)
        SkylaLog.add("FOCUS", "off, caught ${Prefs.focusCaught} times")
    }

    fun seen(service: AccessibilityService, pkg: String) {
        if (Prefs.focusUntil == 0L || !on || resting) return
        if (list.isEmpty()) list = blocked(service)
        if (pkg !in list) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - shownAt < 400) return
        shownAt = now
        Prefs.focusCaught++
        SkylaLog.add("FOCUS", "blocked an app, ${Prefs.focusCaught} times now")
        if (Actions.dryRun) return
        runCatching { service.startActivity(Intent(service, FocusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    }
}
