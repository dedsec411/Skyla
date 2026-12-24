package com.skyla.assistant.brain

object Timetable {
    data class Box(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val cx get() = (left + right) / 2
        val cy get() = (top + bottom) / 2
        val h get() = bottom - top
    }

    private val days = Regex("^(mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)[a-z]*\\.?$", RegexOption.IGNORE_CASE)
    private val dayKey = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    private val span = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?\\s*(?:-|–|—|to|till)\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE)
    private val one = Regex("^(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?$", RegexOption.IGNORE_CASE)
    private val room = Regex("\\b((?:room|lab|hall|block|cr|lh|rm)[ .-]*(?:no\\.? ?)?[a-z]?-?\\d{1,4}[a-z]?|[a-z]{1,3}-\\d{1,4}[a-z]?)\\b", RegexOption.IGNORE_CASE)

    private fun day(s: String): Int? = days.find(s.trim().trimEnd(':', '.'))?.let { m -> dayKey.indexOf(m.value.take(3).lowercase()) + 1 }?.takeIf { it > 0 }

    private fun minutes(h: String, m: String, ap: String): Int {
        var x = h.toInt()
        if (ap.equals("pm", true) && x < 12) x += 12
        if (ap.equals("am", true) && x == 12) x = 0
        if (ap.isEmpty() && x in 1..7) x += 12
        return x * 60 + (m.toIntOrNull() ?: 0)
    }

    fun time(s: String): Pair<Int, Int?>? {
        span.find(s)?.let { m ->
            val g = m.groupValues
            if (g[1].toInt() > 23 || g[4].toInt() > 23) return null
            val a = minutes(g[1], g[2], g[3].ifEmpty { if (g[6].isNotEmpty() && g[1].toInt() % 12 <= g[4].toInt() % 12) g[6] else "" })
            var b = minutes(g[4], g[5], g[6])
            if (b <= a && b + 720 < 1440) b += 720
            return if (b > a && b - a <= 360) a to b else null
        }
        one.find(s.trim())?.let { return minutes(it.groupValues[1], it.groupValues[2], it.groupValues[3]) to null }
        return null
    }

    private data class Slot(val start: Int, val end: Int?, val at: Int)

    fun read(boxes: List<Box>): List<Lesson> {
        val dayBoxes = boxes.mapNotNull { b -> day(b.text)?.let { it to b } }.distinctBy { it.first }
        val timeBoxes = boxes.mapNotNull { b -> time(b.text)?.let { it to b } }
        val busy = timeBoxes.count { (_, b) -> b.text.replace(span, " ").replace(Regex("(?i)\\b(am|pm|to)\\b"), " ").count { it.isLetter() } >= 2 }
        if (dayBoxes.size < 2 || timeBoxes.isEmpty() || busy * 2 >= timeBoxes.size) return lines(boxes)
        val daysDown = dayBoxes.maxOf { it.second.cy } - dayBoxes.minOf { it.second.cy } > dayBoxes.maxOf { it.second.cx } - dayBoxes.minOf { it.second.cx }
        fun along(b: Box) = if (daysDown) b.cy else b.cx
        fun across(b: Box) = if (daysDown) b.cx else b.cy
        val head = timeBoxes.groupBy { (_, b) -> across(b) / maxOf(20, b.h * 2) }
        val lead = if (daysDown) timeBoxes.minOf { it.second.cy } else timeBoxes.minOf { it.second.cx }
        val slots = timeBoxes.filter { (_, b) -> kotlin.math.abs(along(b) - lead) < maxOf(60, b.h * 3) }.map { (t, b) -> Slot(t.first, t.second, across(b)) }.sortedBy { it.at }.let { l -> if (head.isEmpty()) emptyList() else l }
        if (slots.isEmpty()) return lines(boxes)
        val filled = slots.mapIndexed { i, s -> if (s.end != null) s else s.copy(end = slots.getOrNull(i + 1)?.start?.takeIf { it > s.start && it - s.start <= 240 }) }
        val ds = dayBoxes.map { (d, b) -> d to along(b) }.sortedBy { it.second }
        val used = (dayBoxes.map { it.second } + timeBoxes.map { it.second }).toSet()
        val dayGap = if (ds.size > 1) ds.zipWithNext { a, b -> b.second - a.second }.sorted()[(ds.size - 1) / 2] else 200
        val slotGap = if (filled.size > 1) filled.zipWithNext { a, b -> b.at - a.at }.sorted()[(filled.size - 1) / 2] else 300
        val cells = HashMap<Pair<Int, Int>, MutableList<Box>>()
        for (b in boxes) {
            if (b in used || b.text.isBlank()) continue
            val d = ds.minByOrNull { kotlin.math.abs(it.second - along(b)) }!!
            val s = filled.indices.minByOrNull { kotlin.math.abs(filled[it].at - across(b)) }!!
            if (kotlin.math.abs(d.second - along(b)) > dayGap * 0.62 || kotlin.math.abs(filled[s].at - across(b)) > slotGap * 0.62) continue
            cells.getOrPut(d.first to s) { mutableListOf() }.add(b)
        }
        return cells.entries.mapNotNull { (k, v) -> cell(v.sortedWith(compareBy({ it.top / maxOf(1, it.h) }, { it.left })).joinToString(" ") { it.text })?.let { (n, r) -> Lesson(n, k.first, filled[k.second].start, filled[k.second].end, r) } }.sortedWith(compareBy({ it.day }, { it.start }))
    }

    private fun cell(raw: String): Pair<String, String?>? {
        val t = raw.replace(Regex("\\s+"), " ").trim()
        if (Regex("^(break|lunch|lunch break|free|off|-|–|_|x|jumma|prayer|namaz|prayer break)$", RegexOption.IGNORE_CASE).matches(t)) return null
        val r = room.find(t)?.value
        val n = (if (r != null) t.replace(r, " ") else t).replace(Regex("[()\\[\\]|]"), " ").replace(Regex("\\s+"), " ").trim(' ', '-', ',', '/')
        if (n.count { it.isLetter() } < 2) return null
        return n.take(48) to r?.uppercase()
    }

    private fun lines(boxes: List<Box>): List<Lesson> {
        val rows = mutableListOf<MutableList<Box>>()
        for (b in boxes.sortedBy { it.cy }) {
            val r = rows.lastOrNull()?.takeIf { kotlin.math.abs(it.last().cy - b.cy) < maxOf(8, b.h * 6 / 10) }
            if (r != null) r.add(b) else rows.add(mutableListOf(b))
        }
        var day: String? = null
        val out = mutableListOf<Lesson>()
        for (r in rows) {
            val text = r.sortedBy { it.left }.joinToString(" ") { it.text }
            val named = r.firstNotNullOfOrNull { b -> b.text.split(" ").firstOrNull { day(it) != null } }
            if (named != null) day = named
            val got = Planner.readLesson(if (named == null && day != null) "$day $text" else text)
            out.addAll(got)
        }
        return out.distinct()
    }
}
