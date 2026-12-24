package com.skyla.assistant.brain

import java.util.Calendar

object Khata {
    data class Entry(val who: String, val amount: Int, val at: Long)
    data class Spend(val what: String, val amount: Int, val at: Long)

    @Volatile var entries: List<Entry> = emptyList()
        private set
    @Volatile var spends: List<Spend> = emptyList()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        val e = mutableListOf<Entry>()
        val s = mutableListOf<Spend>()
        for (l in text.lines()) {
            val p = l.split("\t")
            runCatching {
                if (p[0] == "U") e.add(Entry(p[1], p[2].toInt(), p[3].toLong()))
                if (p[0] == "S") s.add(Spend(p[1], p[2].toInt(), p[3].toLong()))
            }
        }
        entries = e
        spends = s
    }

    @Synchronized private fun put(e: List<Entry>, s: List<Spend>) {
        entries = e
        spends = s.takeLast(1500)
        fun c(x: String) = x.replace(Regex("[\\t\\n]"), " ")
        save((entries.map { "U\t${c(it.who)}\t${it.amount}\t${it.at}" } + spends.map { "S\t${c(it.what)}\t${it.amount}\t${it.at}" }).joinToString("\n"))
    }

    fun nice(who: String) = who.trim().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    fun match(who: String): String? {
        val names = entries.map { it.who }.distinct()
        return names.firstOrNull { it.equals(who.trim(), true) } ?: names.map { it to SoundMatch.name(who, it) }.filter { it.second >= 0.85f }.maxByOrNull { it.second }?.first
    }

    fun balance(who: String) = entries.filter { it.who == who }.sumOf { it.amount }

    fun open(): List<Pair<String, Int>> = entries.groupBy { it.who }.map { (w, l) -> w to l.sumOf { it.amount } }.filter { it.second != 0 }.sortedByDescending { kotlin.math.abs(it.second) }

    fun add(who: String, amount: Int, now: Long = System.currentTimeMillis()): Pair<String, Int> {
        val name = match(who) ?: nice(who)
        put(entries + Entry(name, amount, now), spends)
        return name to balance(name)
    }

    fun clear(who: String) = put(entries.filterNot { it.who == who }, spends)

    fun spend(what: String, amount: Int, now: Long = System.currentTimeMillis()) = put(entries, spends + Spend(what.trim(), amount, now))

    fun undoSpend(): Spend? = spends.lastOrNull()?.also { put(entries, spends.dropLast(1)) }

    fun since(span: String, now: Calendar = Calendar.getInstance()): List<Spend> {
        val c = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            when (span) {
                "week" -> add(Calendar.DAY_OF_YEAR, -6)
                "month" -> set(Calendar.DAY_OF_MONTH, 1)
                "yesterday" -> add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        val end = if (span == "yesterday") c.timeInMillis + 86_400_000L else Long.MAX_VALUE
        return spends.filter { it.at >= c.timeInMillis && it.at < end }
    }

    private val units = mapOf(
        "ek" to 1, "aik" to 1, "do" to 2, "teen" to 3, "chaar" to 4, "char" to 4, "paanch" to 5, "panch" to 5, "chay" to 6, "chhe" to 6, "che" to 6, "saat" to 7, "sat" to 7, "aath" to 8, "ath" to 8, "nau" to 9, "das" to 10, "dus" to 10,
        "gyarah" to 11, "barah" to 12, "bara" to 12, "terah" to 13, "chaudah" to 14, "pandrah" to 15, "solah" to 16, "satrah" to 17, "atharah" to 18, "unnees" to 19, "bees" to 20, "pachees" to 25, "pachis" to 25, "tees" to 30, "paintees" to 35, "chalees" to 40, "pentalees" to 45, "pachaas" to 50, "pachas" to 50, "saath" to 60, "sattar" to 70, "pichattar" to 75, "assi" to 80, "nabbay" to 90, "nabbe" to 90
    )
    private val scale = mapOf("sau" to 100, "so" to 100, "hazar" to 1000, "hazaar" to 1000, "lakh" to 100_000, "hundred" to 100, "thousand" to 1000)
    private val half = mapOf("derh" to 1.5, "dedh" to 1.5, "dhai" to 2.5, "adhai" to 2.5)

    private val piece = "(?:\\d[\\d,]*k?|${(units.keys + scale.keys + half.keys + listOf("sarhe", "sawa", "paune")).sortedByDescending { it.length }.joinToString("|")})"
    val money = "$piece(?: $piece)*(?: (?:rupay|rupaye|rupee|rupees|rupiye|rs|ki rakam))?"

    fun amount(raw: String): Int? {
        val t = Words.normalizeNumbers(raw.lowercase()).replace(",", "").replace(Regex(" (rupay|rupaye|rupee|rupees|rupiye|rs|ki rakam)$"), "").trim()
        var total = 0.0
        var part = 0.0
        var add = 0.0
        for (w in t.split(" ")) {
            val n = w.toIntOrNull() ?: Regex("^(\\d+)k$").find(w)?.let { it.groupValues[1].toInt() * 1000 }
            when {
                w == "sarhe" -> add = 0.5
                w == "sawa" -> add = 0.25
                w == "paune" -> add = -0.25
                n != null -> part += n
                w in half -> part += half.getValue(w)
                w in units -> part += units.getValue(w) + add.also { add = 0.0 }
                w in scale -> {
                    val s = scale.getValue(w)
                    if (part == 0.0) part = 1.0 + add
                    add = 0.0
                    if (s == 100) part *= 100 else {
                        total += part * s
                        part = 0.0
                    }
                }
                else -> return null
            }
        }
        return (total + part).toInt().takeIf { it in 1..50_000_000 }
    }
}
