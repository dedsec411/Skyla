package com.skyla.assistant.brain

import java.util.Calendar

object Medicines {
    data class Med(val name: String, val times: List<Int>)
    data class Dose(val med: Med, val minute: Int, val at: Long)

    private const val STEP = 15 * 60_000L
    private const val NAGS = 2

    @Volatile var all: List<Med> = emptyList()
        private set
    @Volatile private var taken: Set<String> = emptySet()
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        val lines = text.lines()
        all = lines.filter { it.startsWith("M\t") }.mapNotNull { l ->
            val p = l.split("\t")
            val t = p.getOrNull(2)?.split(",")?.mapNotNull { it.toIntOrNull() }?.filter { it in 0..1439 }.orEmpty()
            if (p.size < 3 || p[1].isBlank() || t.isEmpty()) null else Med(p[1], t)
        }
        taken = lines.filter { it.startsWith("T\t") }.map { it.drop(2) }.toSet()
    }

    @Synchronized private fun store(m: List<Med>, t: Set<String>) {
        all = m
        taken = t.toList().takeLast(200).toSet()
        save((m.map { "M\t${it.name}\t${it.times.joinToString(",")}" } + taken.map { "T\t$it" }).joinToString("\n"))
    }

    fun add(name: String, times: List<Int>): Med {
        val n = name.trim().replace(Regex("[\\t\\n]"), " ").split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        val med = Med(n, times.distinct().sorted())
        store(all.filterNot { it.name.equals(n, true) } + med, taken)
        return med
    }

    fun find(name: String): Med? = all.map { it to SoundMatch.name(name, it.name) }.filter { it.second >= 0.7f }.maxByOrNull { it.second }?.first

    fun remove(m: Med) = store(all - m, taken)

    private fun key(name: String, minute: Int, day: Calendar) = "${day.get(Calendar.YEAR)}-${day.get(Calendar.DAY_OF_YEAR)}|$minute|$name"

    private fun on(day: Calendar, minute: Int): Long = (day.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, minute / 60)
        set(Calendar.MINUTE, minute % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun today(now: Calendar): List<Dose> = all.flatMap { m -> m.times.map { Dose(m, it, on(now, it)) } }.sortedBy { it.at }

    fun isTaken(d: Dose, now: Calendar) = key(d.med.name, d.minute, now) in taken

    fun due(now: Calendar): List<Dose> = today(now).filter { !isTaken(it, now) && it.at <= now.timeInMillis + 30 * 60_000L && it.at > now.timeInMillis - 6 * 3_600_000L }

    fun take(now: Calendar, name: String? = null): List<Dose> {
        val wanted = name?.let { find(it) }
        val list = due(now).filter { wanted == null || it.med == wanted }
        if (list.isNotEmpty()) store(all, taken + list.map { key(it.med.name, it.minute, now) })
        return list
    }

    fun next(now: Calendar): Dose? {
        today(now).firstOrNull { it.at > now.timeInMillis && !isTaken(it, now) }?.let { return it }
        val t = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        return today(t).firstOrNull()
    }

    fun alerts(now: Calendar): List<Planner.Alert> {
        val out = mutableListOf<Planner.Alert>()
        for (plus in 0..1) {
            val day = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, plus) }
            for (d in today(day)) {
                if (isTaken(d, day)) continue
                for (k in 0..NAGS) {
                    val at = d.at + k * STEP
                    if (at > now.timeInMillis) {
                        out.add(Planner.Alert(at, if (k == 0) "Medicine time: ${d.med.name}." else "Did you take ${d.med.name}?"))
                        break
                    }
                }
            }
        }
        return out
    }

    private val hours = mapOf("ek" to 1, "aik" to 1, "do" to 2, "teen" to 3, "chaar" to 4, "char" to 4, "paanch" to 5, "panch" to 5, "chay" to 6, "chhe" to 6, "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12)
    private val part = "subah|dopehar|dopahar|shaam|sham|raat|morning|afternoon|evening|night"
    private val clock = Regex("(?:\\b($part)(?: ko| ke| mein)? )?(?:\\b(sarhe|sawa|paune) )?\\b(\\d{1,2}|${hours.keys.joinToString("|")})(?::(\\d{2}))? ?(am|pm|baje|bajay|o'?clock)\\b(?: in the ($part))?|\\b(?:at|and|aur) (\\d{1,2})(?::(\\d{2}))?(?= and| aur|$)")
    private val meals = mapOf("nashte ke baad" to 9 * 60, "nashtay ke baad" to 9 * 60, "after breakfast" to 9 * 60, "lunch ke baad" to 14 * 60, "after lunch" to 14 * 60, "dopehar ke khane ke baad" to 14 * 60, "raat ke khane ke baad" to 21 * 60, "after dinner" to 21 * 60, "dinner ke baad" to 21 * 60, "sone se pehle" to 22 * 60, "before bed" to 22 * 60, "at bedtime" to 22 * 60)

    fun times(text: String): Pair<List<Int>, String> {
        var t = " " + Words.normalizeNumbers(text.lowercase()) + " "
        val out = mutableListOf<Int>()
        for ((k, v) in meals) if (" $k " in t) {
            out.add(v)
            t = t.replace(" $k ", " ")
        }
        t = t.replace(clock) { m ->
            val g = m.groupValues
            val raw = g[3].ifEmpty { g[7] }
            var h = raw.toIntOrNull() ?: hours[raw] ?: return@replace m.value
            var min = (g[4].ifEmpty { g[8] }).toIntOrNull() ?: 0
            if (h > 23 || min > 59) return@replace m.value
            when (g[2]) {
                "sarhe" -> min = 30
                "sawa" -> min = 15
                "paune" -> {
                    h = if (h == 1) 12 else h - 1
                    min = 45
                }
            }
            when (val p = g[1].ifEmpty { g[6] }.ifEmpty { g[5].takeIf { it == "am" || it == "pm" }.orEmpty() }) {
                "subah", "morning", "am" -> if (h == 12) h = 0
                "raat", "night" -> if (h in 5..11) h += 12 else if (h == 12) h = 0
                "" -> if (h in 1..5) h += 12
                else -> if (h < 12 && p.isNotEmpty()) h += 12
            }
            out.add(h * 60 + min)
            " "
        }
        return out.distinct().sorted() to t.replace(Regex("\\s+"), " ").trim()
    }

    private const val MED = "(?:dawai|dawa|dawaai|goli|goliyan|goliyaan|tablet|tablets|syrup|insulin|medicine|medicines|medication|pill|pills|capsule)"
    private val medical = Regex("\\b$MED\\b")
    private val noise = Regex("\\b(mujhe|mujh ko|please|zara|roz|rozana|daily|every|day|everyday|yaad|dilana|dilao|dila|dena|dila do|lagao|laga|do|reminder|remind|me|to|take|my|the|a|an|for|at|and|aur|ki|ka|ke|ko|hai|leni|lena|khani|khana|add|set|karo|kar|new|naya|nayi|baje|in|of|with|after|before|her|har|din|named|called|name)\\b")

    fun parse(t: String): Cmd? {
        if (Regex("^(?:(?:maine |main ne |i have |i've |i )?(?:meri |my |apni )?(?:$MED )?(?:le li|le li hai|kha li|kha li hai|le liya|took|taken|had)(?: (?:my |the )?$MED)?)$").matches(t) && (medical.containsMatchIn(t) || t in setOf("le li", "kha li", "le li hai", "kha li hai"))) return Cmd.Medicine("taken")
        Regex("^(?:maine |i )?(?:took )?(?:my )?([a-z]{3,20}) (?:le li|kha li)(?: hai)?$").find(t)?.let { m -> if (find(m.groupValues[1]) != null) return Cmd.Medicine("taken", m.groupValues[1]) }
        if (!medical.containsMatchIn(t) && !Regex("^remind me to take [a-z]").containsMatchIn(t) && !Regex("^[a-z ]+ (?:lene|khane) ka (?:yaad|reminder)").containsMatchIn(t)) return null
        if (Regex("\\b(hatao|hata do|mitao|delete|remove|band karo|stop|cancel|khatam)\\b").containsMatchIn(t)) {
            val n = t.replace(Regex("\\b(hatao|hata do|mitao|delete|remove|band karo|stop|cancel|khatam|reminder|reminders)\\b"), " ").replace(medical, " ").replace(noise, " ").replace(Regex("\\s+"), " ").trim()
            return Cmd.Medicine("remove", n)
        }
        val (at, rest) = times(t)
        val name = rest.replace(medical, " ").replace(noise, " ").replace(Regex("[^a-z0-9 -]"), " ").replace(Regex("\\s+"), " ").trim()
        val daily = at.size > 1 || Regex("\\b(every|daily|each|roz|rozana)\\b").containsMatchIn(t)
        if (t.startsWith("remind me") && !daily) return null
        if (at.isNotEmpty()) return Cmd.Medicine("add", name, at)
        if (Regex("\\b(kab|kaun si|kaunsi|kon si|konsi|which|what|when|list|batao|next|agli|dikhao)\\b").containsMatchIn(t)) return Cmd.Medicine("list")
        if (Regex("\\b(yaad|remind|reminder|add|lagao|take)\\b").containsMatchIn(t)) return Cmd.Medicine("ask", name)
        return null
    }
}
