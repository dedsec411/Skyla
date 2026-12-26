package com.skyla.assistant.actions

import android.content.Context
import com.skyla.assistant.brain.Cmd
import com.skyla.assistant.brain.Khata
import com.skyla.assistant.brain.Namaz
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.brain.Reply
import com.skyla.assistant.core.Prefs
import java.util.Calendar
import kotlin.math.abs

object DayBook {
    internal const val NO_CITY = "Tell me your city first. Set your home city in my settings, and I'll know your prayer times."

    fun place(ctx: Context): Pair<Double, Double>? = Prefs.homeCity.takeIf { it.isNotBlank() }?.let { Namaz.town(it) } ?: Knowledge.lastLocation(ctx)

    fun namaz(ctx: Context, what: String): Reply {
        if (what == "alerts_off") {
            Prefs.namazAlerts = false
            PlannerAlarms.schedule(ctx)
            return Reply("Prayer alerts are off.")
        }
        if (what.startsWith("hush")) return HomeBook.hush(ctx, what == "hush_on", place(ctx) != null)
        val (lat, lng) = place(ctx) ?: return Reply(NO_CITY)
        if (what == "alerts_on") {
            Prefs.namazAlerts = true
            PlannerAlarms.schedule(ctx)
            return Reply("Prayer alerts are on. I'll tell you at each prayer time.")
        }
        val now = Calendar.getInstance()
        val today = Namaz.day(lat, lng, now, Prefs.asrHanafi) ?: return Reply("I couldn't work out prayer times for your city.")
        fun left(at: Long): String {
            val mins = ((at - now.timeInMillis) / 60_000L).toInt()
            return if (mins < 60) "$mins minutes" else "${mins / 60} hour${if (mins >= 120) "s" else ""}" + if (mins % 60 == 0) "" else " and ${mins % 60} minutes"
        }
        if (what == "all") return Reply("Prayer times today: " + today.filter { it.name != "Sunrise" }.joinToString(", ") { "${it.name} ${Planner.time(it.at)}" } + ".")
        if (what == "next") {
            val n = Namaz.next(lat, lng, now, Prefs.asrHanafi) ?: return Reply("I couldn't work out prayer times for your city.")
            return Reply("Next is ${n.name} at ${Planner.time(n.at)}, in ${left(n.at)}.")
        }
        val name = when (what) {
            "iftar" -> "Maghrib"
            "sehri" -> "Fajr"
            else -> what
        }
        var hit = today.first { it.name == name }
        var day = "today"
        if (hit.at <= now.timeInMillis && (name == "Fajr" || now.timeInMillis - hit.at > 3 * 3_600_000L)) {
            hit = Namaz.day(lat, lng, (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }, Prefs.asrHanafi)?.first { it.name == name } ?: hit
            day = "tomorrow"
        }
        return when (what) {
            "iftar" -> Reply("Iftar is at ${Planner.time(hit.at)} $day.")
            "sehri" -> Reply("Sehri ends at ${Planner.time(hit.at)} $day.")
            else -> Reply("$name is at ${Planner.time(hit.at)} $day.")
        }
    }

    private fun state(name: String, sum: Int) = when {
        sum > 0 -> "$name owes you $sum rupees."
        sum < 0 -> "You owe $name ${-sum} rupees."
        else -> "You and $name are even."
    }

    fun udhaar(cmd: Cmd.Udhaar): Reply {
        val dry = Actions.dryRun
        fun write(amount: Int): Reply {
            if (dry) return Reply("Test mode. Nothing was written.")
            val (name, sum) = Khata.add(cmd.who, amount)
            return Reply("Written down. ${state(name, sum)}")
        }
        return when (cmd.op) {
            "lent", "paid_them" -> write(cmd.amount)
            "owe", "paid_me" -> write(-cmd.amount)
            "clear" -> {
                val name = Khata.match(cmd.who) ?: return Reply("I have nothing written for ${Khata.nice(cmd.who)}.")
                if (dry) return Reply("Test mode. Nothing was cleared.")
                val sum = Khata.balance(name)
                Khata.clear(name)
                Reply("Cleared $name, it was ${abs(sum)} rupees.")
            }
            "one" -> {
                val name = Khata.match(cmd.who) ?: return Reply("I have nothing written for ${Khata.nice(cmd.who)}.")
                Reply(state(name, Khata.balance(name)))
            }
            else -> {
                val open = Khata.open()
                if (open.isEmpty()) return Reply("Nobody owes anybody. All clear!")
                Reply(open.take(6).joinToString(" ") { (n, s) -> state(n, s) } + if (open.size > 6) " ${open.size - 6} more are in my settings." else "")
            }
        }
    }

    fun spend(cmd: Cmd.Spend): Reply = when (cmd.op) {
        "add" -> if (Actions.dryRun) Reply("Test mode. Nothing was written.") else {
            Khata.spend(cmd.what, cmd.amount)
            Reply("Written, ${cmd.amount} rupees for ${cmd.what}. Today's total is ${Khata.since("today").sumOf { it.amount }}.")
        }
        "undo" -> Khata.undoSpend()?.let { Reply("Removed ${it.amount} rupees for ${it.what}.") } ?: Reply("No expenses written yet.")
        else -> {
            val list = Khata.since(cmd.what)
            val label = when (cmd.what) {
                "week" -> "this week"
                "month" -> "this month"
                else -> cmd.what
            }
            if (list.isEmpty()) Reply("No expenses $label.")
            else {
                val top = list.groupBy { it.what.lowercase() }.mapValues { e -> e.value.sumOf { it.amount } }.entries.maxByOrNull { it.value }
                Reply("You spent ${list.sumOf { it.amount }} rupees $label." + if (top != null && list.size > 2) " Most went on ${top.key}, ${top.value}." else "")
            }
        }
    }

    fun power(ctx: Context, cmd: Cmd.PowerCut): Reply {
        if (cmd.op == "add" || cmd.op == "clear") {
            if (Actions.dryRun) return Reply("Test mode. Nothing was written.")
            if (cmd.op == "clear") PowerCuts.clear() else PowerCuts.add(PowerCuts.Cut(cmd.from, cmd.to))
            PlannerAlarms.schedule(ctx)
            return Reply(if (cmd.op == "clear") "Load shedding times cleared." else "Load shedding saved, ${PowerCuts.clock(cmd.from)} to ${PowerCuts.clock(cmd.to)}. I'll warn you 15 minutes before.")
        }
        val now = Calendar.getInstance()
        PowerCuts.current(now)?.let { return Reply("The power should be back at ${PowerCuts.clock(it.to)}.") }
        val n = PowerCuts.next(now) ?: return Reply("You haven't told me the load shedding times. Say, bijli do baje se chaar baje tak jati hai.")
        return Reply("Next load shedding is ${PowerCuts.clock(n.from)} to ${PowerCuts.clock(n.to)}.")
    }

    fun alerts(ctx: Context, now: Calendar): List<Planner.Alert> {
        val out = (PowerCuts.alerts(now) + CareBook.alerts(ctx, now) + HomeBook.alerts(ctx, now)).toMutableList()
        if (Prefs.namazAlerts) place(ctx)?.let { (lat, lng) ->
            Namaz.next(lat, lng, now, Prefs.asrHanafi)?.let { out.add(Planner.Alert(it.at, "It's time for ${it.name}.")) }
        }
        return out
    }
}
