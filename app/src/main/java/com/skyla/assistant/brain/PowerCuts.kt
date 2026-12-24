package com.skyla.assistant.brain

import java.util.Calendar

object PowerCuts {
    data class Cut(val from: Int, val to: Int)

    @Volatile var cuts: List<Cut> = emptyList()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        cuts = text.split(";").mapNotNull { l -> l.split("-").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { Cut(it[0], it[1]) } }
    }

    private fun put(l: List<Cut>) {
        cuts = l.distinct().sortedBy { it.from }
        save(cuts.joinToString(";") { "${it.from}-${it.to}" })
    }

    fun add(c: Cut) = put(cuts.filterNot { it.from == c.from } + c)
    fun remove(c: Cut) = put(cuts - c)
    fun clear() = put(emptyList())

    fun clock(minute: Int): String = Words.spokenTime(Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minute / 60 % 24)
        set(Calendar.MINUTE, minute % 60)
    })

    private fun coming(now: Calendar, minute: Int): Long {
        val c = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, minute / 60 % 24)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now.timeInMillis) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun next(now: Calendar): Cut? = cuts.minByOrNull { coming(now, it.from) }

    fun current(now: Calendar): Cut? {
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return cuts.firstOrNull { if (it.from <= it.to) m in it.from until it.to else m >= it.from || m < it.to }
    }

    fun alerts(now: Calendar): List<Planner.Alert> = cuts.map {
        Planner.Alert(coming(now, (it.from - 15 + 1440) % 1440), "Load shedding in 15 minutes, until ${clock(it.to)}. Charge your phone now.")
    }

    private val hour = "(?:(subah|dopehar|dopahar|shaam|sham|raat) (?:ke |ko )?)?(?:(sarhe|sawa|paune) )?(\\d{1,2}|${listOf("ek", "aik", "do", "teen", "chaar", "char", "paanch", "panch", "chay", "chhe", "saat", "aath", "nau", "das", "gyarah", "barah").joinToString("|")})(?::(\\d{2}))?(?: baje| o'clock)?(?: ?(am|pm))?"
    private val range = Regex("$hour (?:se|to|till|until|-) $hour")

    private fun minute(m: List<String>, near: Int?): Int? {
        val (part, frac, raw, min) = m
        var h = Khata.amount(raw) ?: return null
        if (h > 23) return null
        var mm = min.toIntOrNull() ?: 0
        when (frac) {
            "sarhe" -> mm = 30
            "sawa" -> mm = 15
            "paune" -> {
                h = if (h == 1) 12 else h - 1
                mm = 45
            }
        }
        val pm = when {
            m[4] == "pm" -> true
            m[4] == "am" -> false
            part == "subah" -> false
            part.startsWith("dop") -> h != 11
            part.startsWith("sha") -> true
            part == "raat" -> h in 7..11
            else -> null
        }
        if (h > 12) return h * 60 + mm
        val twelve = h % 12
        if (pm != null) return (twelve + if (pm) 12 else 0) * 60 + mm
        val a = twelve * 60 + mm
        val b = a + 720
        if (near != null) return listOf(a, b).minByOrNull { (it - near + 1440) % 1440 }
        return if (twelve in 6..11) a else b
    }

    fun read(text: String): Cut? {
        val m = range.find(text) ?: return null
        val g = m.groupValues
        val from = minute(g.subList(1, 6), null) ?: return null
        val to = minute(g.subList(6, 11), from) ?: return null
        return if (from == to) null else Cut(from, to)
    }
}
