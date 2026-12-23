package com.skyla.assistant.brain

import java.util.Calendar

data class Lesson(val name: String, val day: Int, val start: Int, val end: Int?, val room: String?)
data class Due(val name: String, val at: Long, val timed: Boolean)

object Planner {
    @Volatile var lessons: List<Lesson> = emptyList()
        private set
    @Volatile var dues: List<Due> = emptyList()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        val l = mutableListOf<Lesson>()
        val d = mutableListOf<Due>()
        for (line in text.lines()) {
            val p = line.split("\t")
            runCatching {
                if (p[0] == "L") l.add(Lesson(p[1], p[2].toInt(), p[3].toInt(), p[4].toIntOrNull(), p[5].ifBlank { null }))
                if (p[0] == "D") d.add(Due(p[1], p[2].toLong(), p[3] == "1"))
            }
        }
        lessons = l.sortedWith(compareBy({ it.day }, { it.start }))
        dues = d.sortedBy { it.at }
    }

    @Synchronized private fun put(l: List<Lesson>, d: List<Due>) {
        lessons = l.distinct().sortedWith(compareBy({ it.day }, { it.start }))
        dues = d.distinct().sortedBy { it.at }
        fun c(s: String?) = s.orEmpty().replace(Regex("[\\t\\n]"), " ")
        save((lessons.map { "L\t${c(it.name)}\t${it.day}\t${it.start}\t${it.end ?: ""}\t${c(it.room)}" } + dues.map { "D\t${c(it.name)}\t${it.at}\t${if (it.timed) 1 else 0}" }).joinToString("\n"))
    }

    fun add(l: List<Lesson>) = put(lessons.filterNot { o -> l.any { it.day == o.day && it.start == o.start } } + l, dues)
    fun add(d: Due) = put(lessons, dues.filterNot { it.name.equals(d.name, true) } + d)
    fun remove(l: Lesson) = put(lessons - l, dues)
    fun remove(d: Due) = put(lessons, dues - d)

    private val dayNames = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    private val dayWord = Regex("\\b(mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun|monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?\\b")
    private fun dayOf(w: String) = dayNames.indexOfFirst { it.startsWith(w.take(3)) } + 1
    fun dayName(d: Int) = dayNames[d - 1].replaceFirstChar { it.uppercase() }
    fun today(c: Calendar) = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

    private val clock = "(\\d{1,2})(?:[: .](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?"
    private val range = Regex("\\b(?:from |at )?$clock\\s*(?:to|-|–|until|till)\\s*$clock(?![\\d])")
    private val single = Regex("\\b(?:at|from|@) $clock(?![\\d])|\\b(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?|\\b(\\d{1,2})\\s*(am|pm)\\b")
    private val roomRe = Regex("\\b(?:in |at )?((?:room|lab|hall|block)(?: (?:no|number))? ?[a-z]?-? ?\\d{1,4}[a-z]?|(?:in |at )[a-z]{1,3}-?\\d{1,4}[a-z]?|[a-z]{1,3}-\\d{1,4})\\b")

    private fun minutes(h: String, m: String, ap: String, near: Int? = null): Int? {
        var hour = h.toIntOrNull() ?: return null
        val min = m.toIntOrNull() ?: 0
        if (hour > 23 || min > 59) return null
        val a = ap.replace(".", "")
        if (a == "pm" && hour < 12) hour += 12
        if (a == "am" && hour == 12) hour = 0
        if (a.isEmpty() && hour in 1..7) hour += 12
        var t = hour * 60 + min
        if (near != null && a.isEmpty() && t < near && t + 720 < 1440) t += 720
        return t
    }

    fun nice(raw: String): String = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { w ->
        if (w.length <= 3 && w !in setOf("and", "the", "of", "for", "lab", "in", "to", "due")) w.uppercase() else w.replaceFirstChar { it.uppercase() }
    }

    private val fillers = Regex("\\b(every|each|class|classes|lecture|course|add|a|an|the|my|i have|i've got|new|on|at|from|of|is|in|for|weekly|please|there is|due|deadline|got)\\b")

    fun readLesson(raw: String): List<Lesson> {
        var t = Words.normalizeNumbers(raw.lowercase()).replace(',', ' ').replace(Regex("\\s+"), " ").trim()
        val days = dayWord.findAll(t).map { dayOf(it.groupValues[1]) }.toSet()
        if (days.isEmpty()) return emptyList()
        val room = roomRe.find(t.replace(range, " ").replace(single, " "))?.groupValues?.get(1)?.trim()
        if (room != null) t = t.replace(room, " ")
        t = t.replace(dayWord, " ").replace(Regex("\\s+"), " ").trim()
        var start: Int? = null
        var end: Int? = null
        range.find(t)?.let { m ->
            val g = m.groupValues
            start = minutes(g[1], g[2], g[3].ifEmpty { if (g[6].isNotEmpty() && (g[1].toInt() % 12) <= (g[4].toInt() % 12)) g[6] else "" })
            end = minutes(g[4], g[5], g[6], start)
            t = t.replace(m.value, " ")
        } ?: single.find(t)?.let { m ->
            val g = m.groupValues
            start = when {
                g[1].isNotEmpty() -> minutes(g[1], g[2], g[3])
                g[4].isNotEmpty() -> minutes(g[4], g[5], g[6])
                else -> minutes(g[7], "", g[8])
            }
            t = t.replace(m.value, " ")
        }
        val s = start ?: return emptyList()
        val name = nice(t.replace(fillers, " ").replace(Regex("[^a-z0-9&+' -]"), " ").replace(Regex("(^|\\s)-+(\\s|$)"), " "))
        if (name.isBlank()) return emptyList()
        return days.map { Lesson(name, it, s, end?.takeIf { e -> e > s }, room?.removePrefix("in ")?.removePrefix("at ")?.uppercase()?.replace("ROOM", "room")?.replace("LAB", "lab")?.replace("HALL", "hall")?.replace("BLOCK", "block")) }
    }

    const val KINDS = "quiz|quizzes|assignment|exam|paper|midterm|mid|final|project|presentation|viva|lab report|report|homework|submission|deadline|test"
    private val kind = Regex("\\b($KINDS)\\b")
    private val months = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
    private val monthRe = "(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec|" + months.joinToString("|") + ")"
    private val dayMonth = Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?(?: of)? $monthRe\\b")
    private val monthDay = Regex("\\b$monthRe (\\d{1,2})(?:st|nd|rd|th)?\\b")

    fun readDue(raw: String, now: Calendar = Calendar.getInstance()): Due? {
        var t = Words.normalizeNumbers(raw.lowercase()).replace(',', ' ').replace(Regex("\\s+"), " ").trim()
        if (!kind.containsMatchIn(t)) return null
        val c = now.clone() as Calendar
        fun cut(v: String) { t = t.replaceFirst(v, " ") }
        val dm = dayMonth.find(t)
        val md = monthDay.find(t)
        when {
            dm != null || md != null -> {
                val (d, mo) = if (dm != null) dm.groupValues[1] to dm.groupValues[2] else md!!.groupValues[2] to md.groupValues[1]
                val dayNo = d.toInt()
                val month = months.indexOfFirst { it.startsWith(mo.take(3)) }
                if (dayNo !in 1..31) return null
                c.set(Calendar.DAY_OF_MONTH, 1)
                c.set(Calendar.MONTH, month)
                if (dayNo > c.getActualMaximum(Calendar.DAY_OF_MONTH)) return null
                c.set(Calendar.DAY_OF_MONTH, dayNo)
                if (c.get(Calendar.DAY_OF_YEAR) < now.get(Calendar.DAY_OF_YEAR)) c.add(Calendar.YEAR, 1)
                cut((dm ?: md!!).value)
            }
            Regex("\\bday after tomorrow\\b").containsMatchIn(t) -> { c.add(Calendar.DAY_OF_YEAR, 2); cut("day after tomorrow") }
            Regex("\\btomorrow\\b").containsMatchIn(t) -> { c.add(Calendar.DAY_OF_YEAR, 1); cut("tomorrow") }
            Regex("\\b(today|tonight)\\b").containsMatchIn(t) -> t = t.replace(Regex("\\b(today|tonight)\\b"), " ")
            Regex("\\bin (\\d{1,2}) days?\\b").containsMatchIn(t) -> { val m = Regex("\\bin (\\d{1,2}) days?\\b").find(t)!!; c.add(Calendar.DAY_OF_YEAR, m.groupValues[1].toInt()); cut(m.value) }
            dayWord.containsMatchIn(t) -> {
                val m = dayWord.find(t)!!
                var ahead = (dayOf(m.groupValues[1]) - today(now) + 7) % 7
                if (ahead == 0) ahead = 7
                if (Regex("\\bnext ${m.value}").containsMatchIn(t) && ahead < 7 && dayOf(m.groupValues[1]) > today(now)) ahead += 7
                c.add(Calendar.DAY_OF_YEAR, ahead)
                cut(m.value)
            }
            else -> return null
        }
        t = t.replace(Regex("\\s+"), " ").trim()
        var timed = false
        var min = 23 * 60 + 59
        single.find(t)?.let { m ->
            val g = m.groupValues
            val v = when {
                g[1].isNotEmpty() -> minutes(g[1], g[2], g[3])
                g[4].isNotEmpty() -> minutes(g[4], g[5], g[6])
                else -> minutes(g[7], "", g[8])
            }
            if (v != null) {
                min = v
                timed = true
                t = t.replace(m.value, " ")
            }
        }
        c.set(Calendar.HOUR_OF_DAY, min / 60)
        c.set(Calendar.MINUTE, min % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis < now.timeInMillis) return null
        val k = kind.find(t)?.value ?: return null
        val subject = t.replace(kind, " ").replace(fillers, " ").replace(Regex("\\b(next|this|submit|have|by|to|in|coming|remember)\\b"), " ").replace(Regex("[^a-z0-9&+' -]"), " ")
        val name = nice("$subject ${if (k == "deadline") "" else k.removeSuffix("zes")}")
        return Due(name.ifBlank { "Deadline" }, c.timeInMillis, timed)
    }

    fun on(day: Int) = lessons.filter { it.day == day }

    fun next(now: Calendar = Calendar.getInstance()): Pair<Lesson, Calendar>? = lessons.map { it to startOf(it, now) }.minByOrNull { it.second.timeInMillis }

    fun startOf(l: Lesson, now: Calendar): Calendar {
        val c = now.clone() as Calendar
        var ahead = (l.day - today(now) + 7) % 7
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        if (ahead == 0 && l.start <= minute) ahead = 7
        c.add(Calendar.DAY_OF_YEAR, ahead)
        c.set(Calendar.HOUR_OF_DAY, l.start / 60)
        c.set(Calendar.MINUTE, l.start % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c
    }

    fun open(now: Long = System.currentTimeMillis()) = dues.filter { it.at >= now }

    data class Alert(val at: Long, val text: String)

    fun alerts(now: Calendar, lead: Int): List<Alert> {
        val out = mutableListOf<Alert>()
        val t = now.timeInMillis
        if (lead > 0) for (l in lessons) {
            var at = startOf(l, now).timeInMillis - lead * 60_000L
            if (at <= t) at += 7 * 86_400_000L
            out.add(Alert(at, "${l.name} starts in $lead minutes${l.room?.let { ", $it" } ?: ""}."))
        }
        for (d in dues) {
            val eve = (now.clone() as Calendar).apply {
                timeInMillis = d.at
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, 19)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            if (eve > t) out.add(Alert(eve, "${d.name} is tomorrow${if (d.timed) " at ${time(d.at)}" else ""}."))
            val near = if (d.timed) d.at - 2 * 3_600_000L else d.at - 6 * 3_600_000L
            if (near > t) out.add(Alert(near, if (d.timed) "${d.name} is in two hours." else "${d.name} is due tonight."))
        }
        return out.sortedBy { it.at }
    }

    fun time(at: Long): String = Words.spokenTime(Calendar.getInstance().apply { timeInMillis = at })
    fun time(l: Lesson): String = Words.spokenTime(Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, l.start / 60)
        set(Calendar.MINUTE, l.start % 60)
    })

    fun line(l: Lesson) = "${l.name} at ${time(l)}${l.room?.let { ", $it" } ?: ""}"

    fun whenDue(d: Due, now: Calendar): String {
        val c = (now.clone() as Calendar).apply { timeInMillis = d.at }
        fun day(x: Calendar) = (x.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val days = Math.round((day(c) - day(now)) / 86_400_000.0).toInt()
        val on = when {
            days == 0 -> "today"
            days == 1 -> "tomorrow"
            days < 7 -> "on ${dayName(today(c))}"
            else -> "on ${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)].replaceFirstChar { it.uppercase() }}"
        }
        return on + if (d.timed) " at ${Words.spokenTime(c)}" else ""
    }

    fun describe(what: String, now: Calendar = Calendar.getInstance()): String {
        fun list(items: List<String>) = if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString(", ") + " and " + items.last()
        return when {
            what == "next" -> next(now)?.let { (l, c) ->
                val gap = ((c.timeInMillis - now.timeInMillis + 59_999L) / 60_000L).toInt()
                val day = if (today(c) == today(now) && gap < 1440) "" else if (gap < 2880 && today(c) == today(now) % 7 + 1) " tomorrow" else " on ${dayName(l.day)}"
                "Your next class is ${l.name}$day at ${time(l)}${l.room?.let { ", $it" } ?: ""}." + if (day.isEmpty() && gap <= 90) " That's in $gap minutes." else ""
            } ?: "You haven't told me your classes yet. Say, add a class DAA on Monday at 9, or type them in Settings under Classes."
            what == "due" -> open(now.timeInMillis).let { d ->
                if (d.isEmpty()) "Nothing due that I know of."
                else "You have ${d.size} coming up. " + list(d.take(4).map { "${it.name} ${whenDue(it, now)}" }) + "."
            }
            else -> {
                val day = when (what) {
                    "today" -> today(now)
                    "tomorrow" -> today(now) % 7 + 1
                    else -> dayNames.indexOf(what) + 1
                }.takeIf { it in 1..7 } ?: return "Which day do you mean?"
                val label = if (what == "today" || what == "tomorrow") what else "on ${dayName(day)}"
                val classes = on(day)
                val due = open(now.timeInMillis).filter { whenDue(it, now).startsWith(if (what == "today" || what == "tomorrow") what else "on ${dayName(day)}") }
                val a = if (lessons.isEmpty()) "You haven't told me your classes yet." else if (classes.isEmpty()) "No classes $label." else "${classes.size} ${if (classes.size == 1) "class" else "classes"} $label: ${list(classes.map { line(it) })}."
                a + if (due.isEmpty()) "" else " Also ${list(due.map { it.name })}."
            }
        }
    }

    fun match(query: String): Any? {
        val all: List<Pair<Any, String>> = open().map { it to it.name } + lessons.map { it to it.name }
        return all.map { it.first to SoundMatch.name(query, it.second) }.filter { it.second >= 0.7f }.maxByOrNull { it.second }?.first
    }
}
