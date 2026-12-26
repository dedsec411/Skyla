package com.skyla.assistant.actions

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.skyla.assistant.access.FocusGuard
import com.skyla.assistant.access.ScamWatch
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.access.SkylaNotificationListener
import com.skyla.assistant.brain.Ammi
import com.skyla.assistant.brain.Bills
import com.skyla.assistant.brain.Cmd
import com.skyla.assistant.brain.Focus
import com.skyla.assistant.brain.Fraud
import com.skyla.assistant.brain.Pending
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.brain.Reply
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.AlertActivity
import com.skyla.assistant.ui.BillActivity
import com.skyla.assistant.ui.LockHud
import com.skyla.assistant.ui.PartyActivity
import com.skyla.assistant.ui.ReportActivity
import com.skyla.assistant.ui.SettingsActivity
import java.time.LocalDate
import java.util.Calendar

object HomeBook {
    private const val TEST = "Test mode. Nothing was changed."
    const val REPORT = "Your Ammi report is ready."
    const val OVER = "Study time is over!"

    private fun go(ctx: Context, to: Class<*>, op: String? = null): () -> Unit = {
        if (!Actions.dryRun) Actions.launchDirect(ctx, Intent(ctx, to).apply { if (op != null) putExtra("op", op) }.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    fun hush(ctx: Context, on: Boolean, placed: Boolean): Reply {
        if (on && !placed) return Reply(DayBook.NO_CITY)
        if (Actions.dryRun) return Reply(TEST)
        Prefs.namazHush = on
        PlannerAlarms.schedule(ctx)
        return Reply(if (on) "Okay, I'll quiet your phone at jamaat time and turn the sound back on after ${Prefs.hushMinutes} minutes. Set your mosque's times in my settings." else "I won't quiet your phone at prayer times any more.")
    }

    fun found(ctx: Context) {
        Siren.stop(ctx)
        AlertActivity.close()
    }

    fun guard(ctx: Context, op: String): Reply = when (op) {
        "find" -> {
            if (Actions.dryRun) Reply("I'm right here! Follow the sound.", done = true)
            else {
                val app = ctx.applicationContext
                SkylaLog.add("FIND", "ringing so you can find the phone")
                Siren.due = true
                Handler(Looper.getMainLooper()).postDelayed({
                    Siren.start(app, Siren.Tune.HELLO, 30_000L, true) { AlertActivity.close() }
                    LockHud.openOwn(app, AlertActivity.intent(app, "find"), "find screen")
                }, 2300)
                Reply("I'm right here! Follow the sound.", done = true)
            }
        }
        "off" -> if (Watchman.state == Watchman.State.OFF) Reply("I'm not guarding right now.") else {
            if (!Actions.dryRun) Watchman.stop("you asked")
            Reply("Okay, guard duty is over.")
        }
        else -> when {
            !Watchman.hasLock(ctx) -> Reply("Set a screen lock first. Without a PIN or fingerprint, anyone could switch me off.")
            Actions.dryRun -> Reply(TEST)
            else -> {
                Watchman.arm(ctx)
                Reply("I'm on guard. Put the phone down now. It locks in a few seconds, and only your unlock stops the alarm.", done = true)
            }
        }
    }

    private fun clock(at: Long) = Planner.time(at)

    fun focus(ctx: Context, cmd: Cmd.Focus): Reply = when (cmd.op) {
        "stop" -> when {
            !FocusGuard.on -> Reply("You're not in study mode.")
            FocusGuard.left() <= 1 -> focusOver(ctx)
            else -> Reply("Really? ${FocusGuard.left()} minutes are left. Should I stop?", expectReply = true, pending = Pending.FocusStop(FocusGuard.left()))
        }
        "left" -> if (FocusGuard.on) Reply("${FocusGuard.left()} minutes left. Keep going!") else Reply("You're not in study mode.")
        "break" -> if (!FocusGuard.on) Reply("You're not in study mode.") else {
            if (!Actions.dryRun) FocusGuard.rest(ctx, cmd.minutes)
            Reply("Okay, ${cmd.minutes} minutes only. I'm watching the clock!")
        }
        else -> {
            val until = Focus.end(cmd, Calendar.getInstance())
            val mins = ((until - System.currentTimeMillis() + 30_000L) / 60_000L).toInt()
            when {
                SkylaAccessibilityService.instance == null -> Reply("I need accessibility access to close apps for you. Turn Skyla on there, then ask me again.", post = {
                    if (!Actions.dryRun) Actions.launchDirect(ctx, Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                })
                mins > 480 -> Reply("That's too long. Eight hours is the most.")
                Actions.dryRun -> Reply(TEST)
                else -> {
                    FocusGuard.start(ctx, until)
                    Reply("Study mode is on till ${clock(until)}. Touch Instagram and I'll know!", done = true)
                }
            }
        }
    }

    fun result(): String {
        val done = ((minOf(System.currentTimeMillis(), Prefs.focusUntil) - Prefs.focusFrom) / 60_000L).toInt().coerceIn(0, 480)
        if (done < 5) return "That was over before it began!"
        return "You studied for $done minutes. " + when (val n = Prefs.focusCaught) {
            0 -> "You never opened a blocked app. I'm proud of you!"
            else -> "I caught you $n ${if (n == 1) "time" else "times"}."
        }
    }

    fun focusOver(ctx: Context): Reply {
        if (Actions.dryRun) return Reply(TEST)
        val r = result()
        FocusGuard.stop(ctx)
        return Reply("Study mode is off. $r")
    }

    fun scam(ctx: Context, op: String): Reply {
        if (op == "check") {
            if (!SkylaNotificationListener.isEnabled(ctx)) return Reply("I need notification access to check your messages.")
            val (who, text) = ScamWatch.latest() ?: return Reply("I don't see a new message. Open its notification and ask me again.")
            val v = Fraud.check(who, text)
            return Reply(when {
                v.bad -> "Careful! This looks like a scam. ${v.kind!!.why}"
                v.score == 2 && v.kind != null -> "I'm not sure about this one. ${v.kind.why}"
                else -> "I see no clear sign of a scam. Still, never share a code or a PIN."
            })
        }
        if (op == "on" && !SkylaNotificationListener.isEnabled(ctx)) return Reply("I need notification access to check your messages.", post = {
            if (!Actions.dryRun) Actions.launchDirect(ctx, Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        })
        if (Actions.dryRun) return Reply(TEST)
        Prefs.scamGuard = op == "on"
        return Reply(if (op == "on") "Fraud guard is on. I check messages on this phone only, and warn you if one looks like a scam." else "Fraud guard is off.")
    }

    fun callHelp(ctx: Context, on: Boolean): Reply {
        if (on && !SkylaNotificationListener.isEnabled(ctx)) return Reply("I need notification access to see who is calling.", post = {
            if (!Actions.dryRun) Actions.launchDirect(ctx, Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        })
        if (Actions.dryRun) return Reply(TEST)
        Prefs.callHelp = if (on) "always" else "off"
        if (!on) return Reply("Hands free calls are off.")
        val may = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ANSWER_PHONE_CALLS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return Reply("Hands free calls are on. I'll say who is calling, and you say yes or no." + if (may) "" else " Allow phone calls in my settings first.", post = if (may) null else go(ctx, SettingsActivity::class.java))
    }

    fun bill(ctx: Context, cmd: Cmd.Bill): Reply {
        val today = LocalDate.now()
        return when (cmd.op) {
            "scan" -> Reply("Show me the bill.", post = go(ctx, BillActivity::class.java, "scan"))
            "paid" -> {
                val b = Bills.find(cmd.name) ?: return Reply("I have no unpaid bill like that.")
                if (Actions.dryRun) return Reply(TEST)
                Bills.pay(b)
                PlannerAlarms.schedule(ctx)
                Reply("Good! I marked the ${b.short} bill as paid.")
            }
            else -> {
                val list = if (cmd.name.isBlank()) Bills.open() else listOfNotNull(Bills.find(cmd.name))
                if (list.isEmpty()) return Reply("You have no unpaid bills saved. Say, scan my bill.")
                Reply(list.take(4).joinToString(" ") { b ->
                    if (b.date.isBefore(today)) "Your ${b.short} bill was due ${Bills.day(b.date, today)}, ${b.amount} rupees." else "Your ${b.short} bill is due ${Bills.day(b.date, today)}, ${b.amount} rupees."
                })
            }
        }
    }

    fun party(ctx: Context, game: String): Reply = Reply("Party time! Add your names and pick a game.", post = go(ctx, PartyActivity::class.java, game), done = true)

    fun report(ctx: Context): Reply = Reply("Let me see how much you used your phone.", post = go(ctx, ReportActivity::class.java), done = true)

    fun mayCount(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return runCatching { ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
    }

    fun digest(ctx: Context): Ammi.Digest? {
        val us = ctx.getSystemService(UsageStatsManager::class.java) ?: return null
        val now = Calendar.getInstance()
        val start = Ammi.midnight(now) - 6 * Ammi.DAY
        val list = ArrayList<Ammi.Ev>()
        val ev = us.queryEvents(start, now.timeInMillis) ?: return null
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val kind = when (e.eventType) {
                1 -> Ammi.OPEN
                2, 23 -> Ammi.CLOSE
                16, 26 -> Ammi.SCREEN_OFF
                18 -> Ammi.UNLOCK
                else -> continue
            }
            list.add(Ammi.Ev(e.packageName.orEmpty(), e.timeStamp, kind))
        }
        if (list.none { it.kind == Ammi.OPEN }) return null
        val homes = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet() + ctx.packageName + "com.android.systemui"
        return Ammi.digest(list, start, now.timeInMillis) { it in homes || it.contains("launcher") }
    }

    fun label(ctx: Context, pkg: String): String = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg.substringAfterLast('.'))

    fun card(ctx: Context): Ammi.Card? = digest(ctx)?.let { Ammi.card(Prefs.userName, it, { p -> label(ctx, p) }, Calendar.getInstance().get(Calendar.WEEK_OF_YEAR)) }

    fun alerts(ctx: Context, now: Calendar): List<Planner.Alert> {
        val out = Bills.alerts(now).toMutableList()
        if (Prefs.focusUntil > now.timeInMillis) out.add(Planner.Alert(Prefs.focusUntil, OVER + " " + run {
            val done = ((Prefs.focusUntil - Prefs.focusFrom) / 60_000L).toInt()
            "You studied for $done minutes. Well done!"
        }))
        if (Prefs.ammiWeekly && mayCount(ctx)) {
            val at = (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                while (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 7)
            }
            out.add(Planner.Alert(at.timeInMillis, REPORT))
        }
        return out
    }
}
