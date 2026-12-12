package com.skyla.assistant.brain

import java.util.Calendar

data class ClockTime(val hour: Int, val minute: Int, val ampm: String?, val tomorrow: Boolean, val dayPart: String?)

object Words {
    private val units = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11,
        "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19
    )
    private val tens = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fourty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    fun normalizeNumbers(input: String): String {
        var text = " " + input.lowercase() + " "
        text = text.replace(Regex("\\bhalf an hour\\b"), "30 minutes")
        text = text.replace(Regex("\\bhalf hour\\b"), "30 minutes")
        text = text.replace(Regex("\\ba quarter of an hour\\b"), "15 minutes")
        text = text.replace(Regex("\\bquarter of an hour\\b"), "15 minutes")
        text = text.replace(Regex("\\b(an|a) (hour|minute|second|day)\\b"), "1 $2")
        text = text.replace(Regex("\\ba couple of\\b"), "2")
        text = text.replace(Regex("\\ba few\\b"), "3")
        text = text.replace(Regex("\\bp\\.? ?m\\.?(?=\\s|$)"), "pm")
        text = text.replace(Regex("\\ba\\.? ?m\\.?(?=\\s|$)"), "am")
        text = text.replace(Regex("\\bo'?clock\\b"), "oclock")
        val tokens = text.trim().split(Regex("\\s+"))
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val w = tokens[i]
            if (isNumberWord(w)) {
                var total = 0L
                var current = 0L
                var lastKind = ""
                var j = i
                while (j < tokens.size) {
                    val t = tokens[j]
                    if (t == "and" && j + 1 < tokens.size && isNumberWord(tokens[j + 1]) && (lastKind == "hundred" || lastKind == "thousand")) {
                        j++
                        continue
                    }
                    val u = units[t]
                    val te = tens[t]
                    if (u != null) {
                        if (lastKind == "unit" || lastKind == "teen") break
                        if (lastKind == "tens" && u >= 10) break
                        current += u
                        lastKind = if (u >= 10) "teen" else "unit"
                    } else if (te != null) {
                        if (lastKind == "unit" || lastKind == "teen" || lastKind == "tens") break
                        current += te
                        lastKind = "tens"
                    } else if (t == "hundred") {
                        current = (if (current == 0L) 1 else current) * 100
                        lastKind = "hundred"
                    } else if (t == "thousand") {
                        total += (if (current == 0L) 1 else current) * 1000
                        current = 0
                        lastKind = "thousand"
                    } else break
                    j++
                }
                var value = (total + current).toString()
                if (j + 1 < tokens.size && tokens[j] == "point" && units[tokens[j + 1]] != null) {
                    val sb = StringBuilder()
                    var k = j + 1
                    while (k < tokens.size && units[tokens[k]] != null && units[tokens[k]]!! < 10) {
                        sb.append(units[tokens[k]])
                        k++
                    }
                    if (sb.isNotEmpty()) {
                        value = "$value.$sb"
                        j = k
                    }
                }
                out.add(value)
                i = maxOf(j, i + 1)
            } else {
                out.add(w)
                i++
            }
        }
        var res = out.joinToString(" ")
        res = res.replace(Regex("\\b(\\d{1,2}) oh (\\d)\\b"), "$1:0$2")
        res = res.replace(Regex("(\\d)\\s*percent"), "$1%")
        return res
    }

    private fun isNumberWord(w: String) = units.containsKey(w) || tens.containsKey(w) || w == "hundred" || w == "thousand"

    fun firstNumber(text: String): Double? =
        Regex("-?\\d+(\\.\\d+)?").find(text)?.value?.toDoubleOrNull()

    fun parseDurationSeconds(text: String): Int? {
        val t = normalizeNumbers(text)
        var total = 0.0
        var found = false
        val re = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:and a half\\s*)?(seconds?|secs?|minutes?|mins?|hours?|hrs?|days?)")
        for (m in re.findAll(t)) {
            val v = m.groupValues[1].toDouble() + if (m.value.contains("and a half")) 0.5 else 0.0
            val unit = m.groupValues[2]
            total += when {
                unit.startsWith("s") -> v
                unit.startsWith("m") -> v * 60
                unit.startsWith("h") -> v * 3600
                else -> v * 86400
            }
            found = true
        }
        val halfRe = Regex("(\\d+) and a half (hours?|minutes?)")
        halfRe.find(t)?.let {
            if (!found) {
                val v = it.groupValues[1].toDouble() + 0.5
                total += if (it.groupValues[2].startsWith("h")) v * 3600 else v * 60
                found = true
            }
        }
        return if (found && total > 0) total.toInt() else null
    }

    fun parseClock(text: String): ClockTime? {
        val t = normalizeNumbers(text)
        val tomorrow = Regex("\\btomorrow\\b").containsMatchIn(t)
        val dayPart = when {
            Regex("\\b(in the morning|this morning|morning)\\b").containsMatchIn(t) -> "am"
            Regex("\\b(in the afternoon|this afternoon|afternoon)\\b").containsMatchIn(t) -> "pm"
            Regex("\\b(in the evening|this evening|evening|tonight|at night)\\b").containsMatchIn(t) -> "pm"
            else -> null
        }
        if (Regex("\\b(noon|midday)\\b").containsMatchIn(t)) return ClockTime(12, 0, "pm", tomorrow, null)
        if (Regex("\\bmidnight\\b").containsMatchIn(t)) return ClockTime(0, 0, "am", true, null)
        Regex("\\b(half|quarter|\\d{1,2}) past (\\d{1,2})\\b").find(t)?.let {
            val m = when (it.groupValues[1]) { "half" -> 30; "quarter" -> 15; else -> it.groupValues[1].toInt() }
            val h = it.groupValues[2].toInt()
            if (h in 0..23 && m in 0..59) return ClockTime(h, m, ampmAfter(t, it.range.last), tomorrow, dayPart)
        }
        Regex("\\b(quarter|\\d{1,2}) (?:to|till|before) (\\d{1,2})\\b").find(t)?.let {
            val m = if (it.groupValues[1] == "quarter") 15 else it.groupValues[1].toInt()
            var h = it.groupValues[2].toInt() - 1
            if (h < 0) h = 23
            if (m in 1..59) return ClockTime(h, 60 - m, ampmAfter(t, it.range.last), tomorrow, dayPart)
        }
        Regex("\\b(\\d{1,2}):(\\d{2})\\s*(am|pm)?").find(t)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].toInt()
            if (h in 0..23 && m in 0..59) return ClockTime(h, m, it.groupValues[3].ifBlank { null }, tomorrow, dayPart)
        }
        Regex("\\b(?:at|for|by|around|to)\\s+(\\d{1,2})(?:\\s+(\\d{1,2}))?\\s*(am|pm|oclock)?").find(t)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].toIntOrNull() ?: 0
            val ap = it.groupValues[3].takeIf { a -> a == "am" || a == "pm" }
            if (h in 0..23 && m in 0..59) return ClockTime(h, m, ap, tomorrow, dayPart)
        }
        Regex("\\b(\\d{1,2})(?:\\s+(\\d{2}))?\\s*(am|pm)\\b").find(t)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].toIntOrNull() ?: 0
            if (h in 1..12 && m in 0..59) return ClockTime(h, m, it.groupValues[3], tomorrow, dayPart)
        }
        Regex("\\b(\\d{1,2})(?:\\s+(\\d{2}))?\\s*oclock\\b").find(t)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].toIntOrNull() ?: 0
            if (h in 0..23) return ClockTime(h, m, null, tomorrow, dayPart)
        }
        return null
    }

    private fun ampmAfter(t: String, idx: Int): String? {
        val rest = t.substring(minOf(idx + 1, t.length))
        return Regex("^\\s*(am|pm)").find(rest)?.groupValues?.get(1)
    }

    fun resolve(ct: ClockTime): Calendar {
        val now = Calendar.getInstance()
        val ap = ct.ampm ?: ct.dayPart
        fun at(hour: Int, addDays: Int): Calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour % 24)
            set(Calendar.MINUTE, ct.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, addDays)
        }
        var h = ct.hour
        if (ap == "pm" && h in 1..11) h += 12
        if (ap == "am" && h == 12) h = 0
        if (ct.tomorrow) {
            if (ap == null && h in 1..6) h += 12
            return at(h, 1)
        }
        val candidates = if (ap == null && h in 1..11) listOf(at(h, 0), at(h + 12, 0), at(h, 1)) else listOf(at(h, 0), at(h, 1))
        return candidates.first { it.after(now) }
    }

    fun spokenTime(cal: Calendar): String {
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        val h12 = if (h % 12 == 0) 12 else h % 12
        val ap = if (h < 12) "AM" else "PM"
        return if (m == 0) "$h12 $ap" else "$h12:${m.toString().padStart(2, '0')} $ap"
    }

    fun spokenDay(cal: Calendar): String {
        val now = Calendar.getInstance()
        val d = cal.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) + 365 * (cal.get(Calendar.YEAR) - now.get(Calendar.YEAR))
        return when (d) {
            0 -> "today"
            1 -> "tomorrow"
            else -> cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, java.util.Locale.US) ?: ""
        }
    }

    fun spokenDuration(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts.add("$h hour" + if (h > 1) "s" else "")
        if (m > 0) parts.add("$m minute" + if (m > 1) "s" else "")
        if (s > 0) parts.add("$s second" + if (s > 1) "s" else "")
        return parts.joinToString(" and ").ifBlank { "0 seconds" }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Float {
        if (a.isEmpty() && b.isEmpty()) return 1f
        val d = levenshtein(a, b)
        return 1f - d.toFloat() / maxOf(a.length, b.length)
    }

    fun squash(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]"), "")

    fun soundKey(word: String): String {
        val w = word.lowercase().replace(Regex("[^a-z]"), "")
        if (w.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append(w[0])
        var last = code(w[0])
        for (c in w.drop(1)) {
            val k = code(c)
            if (k != '0' && k != last) sb.append(k)
            if (c != 'h' && c != 'w') last = k
        }
        return sb.toString().padEnd(4, '0').take(4)
    }

    private fun code(c: Char): Char = when (c) {
        'b', 'f', 'p', 'v' -> '1'
        'c', 'g', 'j', 'k', 'q', 's', 'x', 'z' -> '2'
        'd', 't' -> '3'
        'l' -> '4'
        'm', 'n' -> '5'
        'r' -> '6'
        else -> '0'
    }
}
