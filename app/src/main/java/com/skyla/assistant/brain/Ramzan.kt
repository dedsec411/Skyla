package com.skyla.assistant.brain

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Calendar

object Ramzan {
    fun isMonth(d: LocalDate): Boolean = HijrahDate.from(d).get(ChronoField.MONTH_OF_YEAR) == 9

    fun next(d: LocalDate): LocalDate {
        var h = HijrahDate.from(d)
        val year = h.get(ChronoField.YEAR)
        h = HijrahDate.of(year, 9, 1)
        if (LocalDate.from(h).isBefore(d) || LocalDate.from(h) == d) h = HijrahDate.of(year + 1, 9, 1)
        return LocalDate.from(h)
    }

    fun answer(d: LocalDate): String {
        if (isMonth(d)) {
            val day = HijrahDate.from(d).get(ChronoField.DAY_OF_MONTH)
            return "It's around day $day of Ramadan. The local moon sighting decides the exact day."
        }
        val n = next(d)
        val days = ChronoUnit.DAYS.between(d, n)
        val month = n.month.name.lowercase().replaceFirstChar { it.uppercase() }
        return "Ramadan should start around ${n.dayOfMonth} $month, about $days days from now. The moon sighting decides the exact day."
    }

    fun alerts(lat: Double, lng: Double, now: Calendar, lead: Int, hanafi: Boolean): List<Planner.Alert> {
        val out = mutableListOf<Planner.Alert>()
        for (plus in 0..1) {
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, plus) }
            val day = Namaz.day(lat, lng, c, hanafi) ?: continue
            val fajr = day.first { it.name == "Fajr" }.at
            val set = day.first { it.name == "Maghrib" }.at
            out.add(Planner.Alert(fajr - lead * 60_000L, "Wake up for sehri! It ends at ${Planner.time(fajr)}."))
            out.add(Planner.Alert(fajr - 10 * 60_000L, "Sehri ends in 10 minutes."))
            out.add(Planner.Alert(set, "It's iftar time! Roza mubarak."))
        }
        return out.filter { it.at > now.timeInMillis }
    }

    fun parse(t: String): Cmd? {
        val named = Regex("\\b(ramzan|ramadan|ramazan|ramadhan|sehri|sehar|iftar|iftari|aftari|roza|roze)\\b").containsMatchIn(t)
        if (!named) return null
        if (Regex("\\b(alarm|alarms|alert|alerts|mode|reminder|reminders|jaga|utha|jagana|uthana)\\b").containsMatchIn(t)) {
            if (Regex("\\b(off|band|stop|hatao|mat)\\b").containsMatchIn(t)) return Cmd.Fasting("off")
            val lead = Regex("\\b(\\d{1,3}) (?:minute|minutes|min)\\b").find(Words.normalizeNumbers(t))?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 15..150 }
            return Cmd.Fasting("on", lead)
        }
        if (Regex("\\b(ramzan|ramadan|ramazan|ramadhan)\\b").containsMatchIn(t) && Regex("\\b(kab|when|kitne din|how many days|start|shuru|date)\\b").containsMatchIn(t)) return Cmd.Fasting("when")
        return null
    }
}
