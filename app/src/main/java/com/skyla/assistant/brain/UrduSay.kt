package com.skyla.assistant.brain

object UrduSay {
    data class Line(val roman: String, val script: String)

    private class Rule(val re: Regex, val slots: List<String>, val says: List<List<Any>>, val weight: Int)
    private class Slot(val name: String)

    @Volatile private var rules: List<Rule> = emptyList()
    @Volatile private var words: Map<String, String> = emptyMap()
    @Volatile private var loose: Map<String, String> = emptyMap()
    @Volatile private var exact: Map<String, String> = emptyMap()
    @Volatile private var moods: Map<String, Map<String, List<String>>> = emptyMap()
    private val made = object : LinkedHashMap<String, Line?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Line?>?) = size > 40
    }
    private val given = object : LinkedHashMap<String, Line>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Line>?) = size > 20
    }
    @Volatile var mood = ""

    val loaded get() = rules.isNotEmpty()
    @Volatile private var plainUrdu: List<String> = emptyList()
    @Volatile private var plainEnglish: List<String> = emptyList()

    fun readyEnglish(): List<String> = plainEnglish

    fun readyScripts(): List<String> {
        val own = moods[mood].orEmpty().values.flatten().filter { !it.contains('{') }
        return (own.take(120) + plainUrdu).distinct().map { script(it) }
    }

    private val slotRe = Regex("\\{([a-z]\\d?)\\}")

    private fun shape(slot: String) = when (slot[0]) {
        'n' -> "(\\d+(?:\\.\\d+)?)"
        't' -> "(\\d{1,2}(?::\\d{2})? [AP]M)"
        'd' -> "(today|tomorrow|(?:on )?[A-Z][a-z]+day)"
        'y' -> "([A-Z][a-z]+day)"
        'u' -> "(\\d+ (?:hour|minute|second)s?(?: and \\d+ (?:minute|second)s?)*)"
        'o' -> "(on|off)"
        'v' -> "(today|tomorrow|on [A-Z][a-z]+day|on \\d{1,2} [A-Z][a-z]+|\\d+ days ago)"
        'b' -> "([A-Z][A-Za-z0-9 -]{1,39}?)"
        'k' -> "(Fajr|Sunrise|Zuhr|Asr|Maghrib|Isha)"
        's' -> "(today|yesterday|this week|this month)"
        'x' -> "((?:(?!\\. )[^:?!]){1,60}?)"
        'w' -> "([a-z][a-z ]+?)"
        'r', 'e', 'p', 'j' -> "([^.!?]+?)"
        else -> "(.+?)"
    }

    fun load(lines: String, dictionary: String) {
        val out = mutableListOf<Rule>()
        val mood = HashMap<String, MutableMap<String, List<String>>>()
        val urduOnes = mutableListOf<String>()
        val englishOnes = mutableListOf<String>()
        for (raw in lines.lines()) {
            if (" => " !in raw) continue
            val (left, right) = raw.split(" => ", limit = 2)
            val says = right.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
            if (left.startsWith("[")) {
                mood.getOrPut(left.substringBefore(']').drop(1)) { HashMap() }[left.substringAfter(']').trim()] = says
                continue
            }
            if ('{' !in left) {
                urduOnes.addAll(says)
                englishOnes.addAll(left.split(" | "))
            }
            for (one in left.split(" | ")) {
                val bonus = if ("{g}" in one) 6 else 0
                val names = slotRe.findAll(one).map { it.groupValues[1] }.toList()
                var at = 0
                val re = StringBuilder("^")
                for (m in slotRe.findAll(one)) {
                    re.append(Regex.escape(one.substring(at, m.range.first))).append(shape(m.groupValues[1]))
                    at = m.range.last + 1
                }
                re.append(Regex.escape(one.substring(at))).append("$")
                out.add(Rule(Regex(re.toString(), RegexOption.DOT_MATCHES_ALL), names, says.map { pieces(it) }, one.replace(slotRe, "").length + bonus))
            }
        }
        val dict = HashMap<String, String>()
        val same = HashMap<String, String>()
        val wide = HashMap<String, String>()
        for (l in dictionary.lines()) {
            val p = l.split("\t")
            if (p.size != 2) continue
            if (p[0].startsWith("=")) {
                same[p[0].drop(1)] = p[1]
                dict.putIfAbsent(key(p[0]), p[1])
                continue
            }
            dict.putIfAbsent(p[0], p[1])
            wide.putIfAbsent(bones(p[0]), p[1])
        }
        words = dict
        loose = wide
        exact = same
        moods = mood
        plainUrdu = urduOnes.distinct()
        plainEnglish = englishOnes.distinct()
        rules = out.sortedByDescending { it.weight }
        synchronized(made) { made.clear() }
    }

    private fun pieces(say: String): List<Any> {
        val list = mutableListOf<Any>()
        var at = 0
        for (m in slotRe.findAll(say)) {
            if (m.range.first > at) list.add(say.substring(at, m.range.first))
            list.add(Slot(m.groupValues[1]))
            at = m.range.last + 1
        }
        if (at < say.length) list.add(say.substring(at))
        return list
    }

    private val glideE = Regex("(?:ai|ei|[ae]y(?![aeiou]))")
    private val glideO = Regex("(?:au|ou|[ao]w(?![aeiou]))")

    fun key(word: String): String {
        var w = word.lowercase().filter { it in 'a'..'z' }
        if (w.length > 3 && w.endsWith("h") && w[w.length - 2] in "aeo") w = w.dropLast(1)
        w = w.replace("chh", "ch").replace("ph", "f").replace("ck", "k").replace("q", "k").replace("v", "w").replace("x", "ks").replace("zh", "z")
            .replace("aa", "a").replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u")
            .replace(glideE, "e").replace(glideO, "o")
        val out = StringBuilder()
        for (c in w) if (out.isEmpty() || out.last() != c) out.append(c)
        return out.toString()
    }

    fun bones(key: String): String = key.filterIndexed { i, c -> i == 0 || i == key.length - 1 || c !in "aeiou" } + if (key.length > 1 && key.last() in "aeiou") "." else ""

    private val token = Regex("[A-Za-z]+(?:['’-][A-Za-z]+)*|[^A-Za-z]+")
    private val ends = mapOf('?' to '؟', ',' to '،')

    private val phrases = listOf("Do Not Disturb" to "ڈو ناٹ ڈسٹرب", "Play Store" to "پلے سٹور", "Skyla Control" to "سکائلا کنٹرول", "AI key" to "اے آئی کی", "WhatsApp" to "واٹس ایپ", "darul hukumat" to "دارالحکومت")

    fun script(roman: String): String {
        var t = roman
        for ((a, b) in phrases) t = t.replace(a, b)
        return t.split("~").mapIndexed { i, s -> if (i % 2 == 1) s else convert(s) }.joinToString("")
    }

    private fun convert(roman: String): String = token.findAll(roman).joinToString("") { m ->
        val w = m.value
        if (!w[0].isLetter() || w[0].code > 127) w.map { ends[it] ?: it }.joinToString("")
        else word(w) ?: w
    }.replace(Regex("\\.(\\s|$)"), "۔$1")

    fun word(w: String): String? {
        exact[w.lowercase()]?.let { return it }
        val k = key(w)
        words[k]?.let { return it }
        if (k.length < 4) return null
        return loose[bones(k)]
    }

    private val day = mapOf("today" to "aaj", "tomorrow" to "kal")
    private val part = Regex("\\b(\\d{1,2})(?::(\\d{2}))? (AM|PM)(?: (today|tomorrow|on [A-Z][a-z]+day|[A-Z][a-z]+day))?")

    fun time(text: String): String {
        val m = part.find(text) ?: return text
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val h24 = h % 12 + if (m.groupValues[3] == "PM") 12 else 0
        val period = when (h24) {
            in 4..11 -> "subah"
            in 12..15 -> "dopehar"
            in 16..18 -> "shaam"
            else -> "raat"
        }
        val next = h % 12 + 1
        val face = when {
            min == 0 -> "$h baje"
            min == 15 -> "sawa $h baje"
            min == 30 && h == 1 -> "derh baje"
            min == 30 && h == 2 -> "dhai baje"
            min == 30 -> "sarhe $h baje"
            min == 45 -> "paune $next baje"
            else -> "$h baj kar $min minute"
        }
        return "$period $face"
    }

    private fun dayOf(d: String) = day[d] ?: Regex("^(\\d+) days ago$").find(d)?.let { "${it.groupValues[1]} din pehle" } ?: d.removePrefix("on ").let { if (it.isBlank()) "" else "$it ko" }

    private fun whens(text: String): String = part.replace(text) { m ->
        val d = m.groupValues[4]
        (if (d.isEmpty()) "" else dayOf(d) + " ") + time(m.value)
    }

    private val weather = listOf(
        "thunderstorm" to "garaj chamak ke saath toofan", "heavy rain" to "tez barish", "light rain" to "halki barish", "drizzle" to "boonda baandi", "shower" to "barish ke chhintay", "rain" to "barish",
        "snow" to "barf bari", "fog" to "dhund", "partly" to "kuch badal", "overcast" to "badal chhaye hue", "cloud" to "badal", "mostly clear" to "zyada tar saaf aasmaan", "clear" to "saaf aasmaan", "sun" to "dhoop"
    )

    private val small = mapOf(
        "an empty message" to "khaali message", "just an emoji" to "sirf emoji", "a link" to "aik link"
    )

    private fun talk(text: String): Line {
        small[text]?.let { return Line(it, script(it)) }
        if (text.any { it in '\u0600'..'\u06FF' }) return Line(text, text)
        val simple = text.split(" ").let { l -> l.size <= 3 && l.all { it.lowercase() in exact || words[key(it)] != null && it.lowercase() !in Hearing.ENGLISH && l.size == 1 } }
        return if (simple || Hearing.isUrdu(text.lowercase())) Line(text, script(text)) else Line(text, text)
    }

    private val says = Regex("(^|\\. )([^.:]{1,30}) says: ")

    private fun fill(slot: String, value: String): Line = when (slot[0]) {
        'n' -> Line(value, value)
        't' -> time(value).let { Line(it, script(it)) }
        'd', 'v' -> dayOf(value).let { Line(it, script(it)) }
        'o' -> (if (value == "on") "on" else "band").let { Line(it, if (it == "on") "آن" else script(it)) }
        'u' -> value.replace(" and ", " ").replace(Regex("\\b1 hour\\b"), "1 ghanta").replace(Regex("hours?"), "ghante").replace(Regex("minutes?"), "minute").replace(Regex("seconds?"), "second").let { Line(it, script(it)) }
        'w' -> (weather.firstOrNull { it.first in value.lowercase() }?.second ?: "mila jula mausam").let { Line(it, script(it)) }
        'e' -> value.removePrefix("on ").let { v ->
            val bits = v.split(" at ")
            val t = listOfNotNull(day[bits[0]] ?: "${bits[0]} ko", bits.getOrNull(1)?.let { time(it) }).joinToString(" ")
            Line(t, script(t))
        }
        'r' -> items(value)
        'y' -> Line(value, script(value))
        'z' -> (Regex("^([A-Z][a-z]+) (\\d+)[a-z]*, (\\d{4})$").find(value)?.let { "${it.groupValues[2]} ${it.groupValues[1]} ${it.groupValues[3]}" } ?: value).let { Line(it, script(it)) }
        'g' -> group(value)
        'k', 'b' -> Line(value, script(value))
        's' -> when (value) { "yesterday" -> "Kal"; "this week" -> "Is hafte"; "this month" -> "Is mahine"; else -> "Aaj" }.let { Line(it, script(it)) }
        'p' -> whens(value).replace(", and ", ", aur ").replace(" and ", " aur ").let { Line(it, script(it)) }
        'm', 'q', 'j' -> talk(value)
        'x' -> Line(value, name(value))
        else -> Line(value, value)
    }

    private fun group(value: String): Line {
        val heads = says.findAll(value).toList()
        if (heads.isEmpty()) return talk(value)
        val parts = heads.mapIndexed { i, h ->
            val body = talk(value.substring(h.range.last + 1, heads.getOrNull(i + 1)?.range?.first ?: value.length))
            Line("${h.groupValues[2]} ne kaha, ${body.roman}", "${name(h.groupValues[2])} نے کہا، ${body.script}")
        }
        return Line(parts.joinToString(". ") { it.roman }, parts.joinToString("۔ ") { it.script })
    }

    private val tail = Regex("^(.*?)(?: at)? (\\d{1,2}(?::\\d{2})? [AP]M(?: (?:today|tomorrow|[A-Z][a-z]+day))?)$")
    private val tailDay = Regex("^(.*?) (today|tomorrow|on [A-Z][a-z]+day)(?: at (\\d{1,2}(?::\\d{2})? [AP]M))?$")

    private fun items(value: String): Line {
        val parts = value.replace(", and ", ", ").replace(" and ", ", ").split(", ").map { one ->
            val m = tailDay.find(one)
            val n = tail.find(one)
            val (what, whenText) = when {
                m != null && m.groupValues[3].isNotEmpty() -> m.groupValues[1] to dayOf(m.groupValues[2]) + " " + time(m.groupValues[3])
                n != null -> n.groupValues[1] to whens(n.groupValues[2])
                m != null -> m.groupValues[1] to (dayOf(m.groupValues[2]) + if (m.groupValues[3].isEmpty()) "" else " " + time(m.groupValues[3]))
                else -> one to ""
            }
            val said = talk(what)
            if (whenText.isEmpty()) said else Line("${said.roman} $whenText", "${said.script} ${script(whenText)}")
        }
        return Line(parts.joinToString(", ") { it.roman }, parts.joinToString("، ") { it.script })
    }

    private fun name(value: String): String = value.split(" ").joinToString(" ") { w -> if (w.all { it.isLetter() && it.code < 128 || it == '-' } && key(w).length >= 3) exact[w.lowercase()] ?: words[key(w)] ?: w else w }

    private fun render(text: String): Line? {
        for (r in rules) {
            val m = r.re.find(text) ?: continue
            val pick = stock(text) ?: r.says.random()
            val roman = StringBuilder()
            val urdu = StringBuilder()
            for (p in pick) if (p is Slot) {
                val i = r.slots.indexOf(p.name)
                val v = fill(p.name, if (i >= 0) m.groupValues[i + 1] else "")
                roman.append(v.roman)
                urdu.append(v.script)
            } else {
                roman.append(p as String)
                urdu.append(script(p))
            }
            return Line(roman.toString().replace("~", "").replaceFirstChar { it.uppercase() }, urdu.toString().replace("~", ""))
        }
        return null
    }

    private fun stock(text: String): List<Any>? = moods[mood]?.get(text)?.random()?.let { pieces(it) }

    private val cut = Regex("(?<=[.!?])\\s+(?=[A-Z0-9\\u0600-\\u06FF])")

    private fun build(text: String): Line? {
        render(text)?.let { return it }
        val parts = text.split(cut)
        if (parts.size < 2) return null
        val done = mutableListOf<Line>()
        var known = 0
        var i = 0
        while (i < parts.size) {
            var hit: Line? = null
            var j = minOf(parts.size, i + 6)
            while (j > i && hit == null) {
                val chunk = parts.subList(i, j).joinToString(" ")
                hit = render(chunk)
                if (hit != null) known += chunk.length else j--
            }
            if (hit == null) {
                done.add(talk(parts[i]))
                i++
            } else {
                done.add(hit)
                i = j
            }
        }
        if (known * 2 < text.length) return null
        return Line(done.joinToString(" ") { it.roman }, done.joinToString(" ") { it.script })
    }

    fun remember(roman: String, script: String) {
        if (roman.isNotBlank()) synchronized(given) { given[roman.trim()] = Line(roman.trim(), script.trim().ifBlank { script(roman) }) }
    }

    @Volatile var speaksScript = false

    fun reads(text: String) = speaksScript && text.count { it in '\u0600'..'\u06FF' } * 2 > text.count { it.isLetter() }

    private val letters = "اے بی سی ڈی ای ایف جی ایچ آئی جے کے ایل ایم این او پی کیو آر ایس ٹی یو وی ڈبلیو ایکس وائی زیڈ".split(" ")
    private val pairs = listOf("sh" to "ش", "ch" to "چ", "kh" to "خ", "gh" to "غ", "ph" to "ف", "th" to "تھ", "ee" to "ی", "oo" to "و", "ai" to "ی", "au" to "و", "ck" to "ک", "qu" to "کو")
    private val single = mapOf('a' to "ا", 'b' to "ب", 'c' to "ک", 'd' to "ڈ", 'e' to "ی", 'f' to "ف", 'g' to "گ", 'h' to "ہ", 'i' to "ی", 'j' to "ج", 'k' to "ک", 'l' to "ل", 'm' to "م", 'n' to "ن", 'o' to "و", 'p' to "پ", 'q' to "ق", 'r' to "ر", 's' to "س", 't' to "ٹ", 'u' to "و", 'v' to "و", 'w' to "و", 'x' to "کس", 'y' to "ی", 'z' to "ز")

    fun sound(script: String): String = Regex("[A-Za-z][A-Za-z']*").replace(script) { m ->
        val w = m.value.replace("'", "")
        when {
            w.length <= 4 && w == w.uppercase() || w.length == 1 -> w.uppercase().map { letters[it - 'A'] }.joinToString(" ")
            else -> exact[w.lowercase()] ?: words[key(w)] ?: spell(w.lowercase())
        }
    }

    private fun spell(w: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < w.length) {
            val two = pairs.firstOrNull { w.startsWith(it.first, i) }
            if (two != null) {
                if (i == 0 && two.first in setOf("ee", "oo", "ai", "au")) out.append("ا")
                out.append(two.second)
                i += 2
                continue
            }
            val c = w[i]
            if (i == 0 && c in "eiou") out.append("ا")
            if (i > 0 && w[i - 1] == c || i > 0 && c == 'e' && i == w.length - 1 || i in 1 until w.length - 1 && c in "aeiu" && w.length > 5 && out.lastOrNull() !in setOf('ا', 'ی', 'و') && i % 2 == 0) {
                i++
                continue
            }
            if (c != 'a' || i == 0 || i == w.length - 1 || w.length <= 5) out.append(single[c].orEmpty())
            i++
        }
        return out.toString()
    }

    fun forget() = synchronized(made) { made.clear() }

    fun line(text: String): Line? {
        val t = text.trim()
        if (t.isEmpty()) return null
        synchronized(given) { given[t] }?.let { return it }
        synchronized(made) { if (made.containsKey(t)) return made[t] }
        val out = when {
            t.any { it in '\u0600'..'\u06FF' } && t.none { it in 'a'..'z' } -> Line(t, t)
            else -> build(t) ?: if (Hearing.isUrdu(t.lowercase()) && Hearing.urduShare(t.lowercase()) >= 0.5f) Line(t, script(t)) else null
        }
        synchronized(made) { made[t] = out }
        return out
    }
}
