package com.skyla.assistant.brain

import java.util.Calendar

object Hush {
    data class Window(val name: String, val from: Long, val to: Long)

    val prayers = listOf("Fajr", "Zuhr", "Asr", "Maghrib", "Isha")
    val usual = mapOf("Fajr" to 30, "Zuhr" to 45, "Asr" to 30, "Maghrib" to 5, "Isha" to 45)

    fun read(text: String): Map<String, Int> = usual + text.split(",").mapNotNull { p ->
        val (n, v) = p.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
        v.toIntOrNull()?.takeIf { n in prayers && it in -1..180 }?.let { n to it }
    }

    fun write(m: Map<String, Int>) = m.entries.joinToString(",") { "${it.key}=${it.value}" }

    fun windows(lat: Double, lng: Double, now: Calendar, after: Map<String, Int>, minutes: Int, hanafi: Boolean): List<Window> {
        val out = mutableListOf<Window>()
        for (plus in -1..1) {
            val day = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, plus) }
            val friday = day.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
            for (t in Namaz.day(lat, lng, day, hanafi).orEmpty()) {
                val wait = after[t.name] ?: continue
                if (wait < 0) continue
                val from = t.at + wait * 60_000L
                out.add(Window(t.name, from, from + (if (friday && t.name == "Zuhr") maxOf(minutes, 60) else minutes) * 60_000L))
            }
        }
        return out.filter { it.to > now.timeInMillis }.sortedBy { it.from }
    }

    fun inside(w: List<Window>, at: Long) = w.firstOrNull { at >= it.from && at < it.to }
    fun edge(w: List<Window>, at: Long): Long? = w.flatMap { listOf(it.from, it.to) }.filter { it > at }.minOrNull()

    private val thing = "(?:(?:namaz|nimaz|namaaz|jamaat|prayer|azan) (?:ke |ka |ki )?(?:waqt |time |times |doran |dauran |mein |par |pe )*(?:phone )?(?:silent|vibrate|khamosh|mute)(?: mode)?|(?:auto|automatic) (?:namaz|prayer) silent|silent (?:my |the )?phone (?:at|during|in) (?:prayer|prayers|namaz)(?: times?)?|(?:prayer|namaz) silent)"
    private val whole = Regex("^(?:(?:turn|switch) (?:on|off) )?$thing(?: (?:karo|kar do|kar dena|kar diya karo|karna|ho jaye|ho|on|off|on karo|off karo|band karo|hatao|lagao|mode on|mode off))?$")
    private val no = Regex("\\b(off|band|hatao|disable|stop)\\b")

    fun parse(t: String): Cmd? = if (whole.matches(t)) Cmd.Namaz(if (no.containsMatchIn(t)) "hush_off" else "hush_on") else null
}
