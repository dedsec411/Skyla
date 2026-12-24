package com.skyla.assistant.brain

object SoundMatch {
    const val SURE = 0.80f
    const val MAYBE = 0.55f
    const val GAP = 0.05f
    private const val ASK = 0.78f

    private val digraphs = listOf("ph" to "f", "sh" to "S", "ch" to "C", "kh" to "k", "gh" to "g", "th" to "t", "ck" to "k", "qu" to "kw", "q" to "k", "x" to "ks")
    private const val vowels = "aeiou"
    private const val soft = "hyw"
    private val near = listOf("sz", "sS", "zS", "zj", "Sj", "CS", "Cj", "bp", "dt", "kg", "mn", "fv", "vw", "hj", "SC", "sC", "fp", "bv").flatMap { listOf(it, it.reversed()) }.toSet()

    fun sounds(raw: String): String {
        var s = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
        for ((a, b) in digraphs) s = s.replace(a, b)
        val out = StringBuilder()
        for (i in s.indices) {
            var c = s[i]
            if (c == 'c') c = if (i + 1 < s.length && s[i + 1] in "eiy") 's' else 'k'
            if (out.isEmpty() || out.last() != c) out.append(c)
        }
        return out.toString()
    }

    private fun drop(c: Char) = when (c) {
        in vowels -> 0.35f
        in soft -> 0.35f
        else -> 0.9f
    }

    private fun swap(a: Char, b: Char): Float = when {
        a == b -> 0f
        a in vowels && b in vowels -> 0.2f
        (a in vowels && b in soft) || (b in vowels && a in soft) -> 0.4f
        "$a$b" in near -> 0.3f
        a in vowels || b in vowels -> 1.1f
        (a == 'l' && b == 'r') || (a == 'r' && b == 'l') -> 0.5f
        else -> 1f
    }

    fun similarity(x: String, y: String): Float = nearness(sounds(x), sounds(y))

    internal fun nearness(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        var prev = FloatArray(b.length + 1)
        for (j in 1..b.length) prev[j] = prev[j - 1] + drop(b[j - 1])
        for (i in 1..a.length) {
            val cur = FloatArray(b.length + 1)
            cur[0] = prev[0] + drop(a[i - 1])
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + drop(a[i - 1]), cur[j - 1] + drop(b[j - 1]), prev[j - 1] + swap(a[i - 1], b[j - 1]))
            }
            prev = cur
        }
        fun weight(s: String) = s.sumOf { drop(it).toDouble() }.toFloat()
        return (1f - prev[b.length] / maxOf(weight(a), weight(b))).coerceIn(0f, 1f)
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    private fun rest(s: String) = s.dropWhile { it !in vowels }

    private fun lostStart(query: String, name: String): Float {
        val q = sounds(query)
        val n = sounds(name)
        if (q.length < 3 || n.length < 4) return 0f
        if (q.length >= 4 && n.length - q.length in 1..3 && n.endsWith(q)) return ASK
        val a = rest(q)
        val b = rest(n)
        return if (a.length < 3 || b.length < 3) 0f else minOf(ASK, nearness(a, b) * 0.84f)
    }

    fun name(query: String, name: String): Float {
        val q = words(query).filterNot { it == "my" }
        val n = words(name)
        if (q.isEmpty() || n.isEmpty()) return 0f
        val joined = q.joinToString("")
        var best = similarity(joined, n.joinToString(""))
        if (n.size > 1) {
            for (part in n) if (part.length >= 3) best = maxOf(best, similarity(joined, part) * 0.96f)
            if (q.size > 1) {
                val each = q.map { w -> n.maxOf { similarity(w, it) } }
                best = maxOf(best, each.average().toFloat() * 0.97f)
            }
        }
        val exact = joined == n.joinToString("") || q.all { it in n }
        if (exact) return maxOf(best, 0.97f)
        best = maxOf(best, lostStart(joined, n.joinToString("")), if (n.size > 1) lostStart(q.last(), n.last()) * 0.9f else lostStart(q.first(), n.first()) * 0.96f)
        return minOf(best, if (sounds(joined).length < 4) 0.78f else 0.96f)
    }

    private val callish = Regex("^(paul|pol|hall|hal|hola|holla|cola|cole|coal|all|fall|hold|gaul|gall|goal|tall|ball|kohl|kol|col|cal|call's|hole|hollow|carl|karl)('s)?\\s+(.+)$")
    private val glued = Regex("^(open|call)([a-z][a-z' -]{1,})$")

    fun repairs(clean: String): List<String> {
        val out = mutableListOf<String>()
        callish.find(clean)?.let { out.add("call " + (if (it.groupValues[2].isNotEmpty()) "s " else "") + it.groupValues[3]) }
        Regex("^(?:what's|whats|what's up|whatsapp?) (?:up )?(.+? saying .+)$").find(clean)?.let { out.add("whatsapp " + it.groupValues[1]) }
        glued.find(clean)?.let { if (!clean.startsWith("opening ")) out.add(it.groupValues[1] + " " + it.groupValues[2].trim()) }
        Regex("^(?:oban|oven|hope in|open's|opens?|upon) (.+)$").find(clean)?.let { out.add("open " + it.groupValues[1]) }
        Regex("^(?:next|fext|hext|ext|texts?) (.+)$").find(clean)?.let { out.add("text " + it.groupValues[1]) }
        val tail = Regex("\\s+(?:on\\s+)?(?:whatsapp|what's app|whats app|(?:onwards|on words) app)$")
        for (s in out.toList() + clean) {
            if (Regex("^(video )?call ").containsMatchIn(s) && tail.containsMatchIn(s)) out.add(s.replace(tail, "").removeSuffix("on").trim() + " on whatsapp")
        }
        return out.distinct().filter { it != clean }
    }

    data class Pick<T>(val item: T, val score: Float, val sure: Boolean)

    fun <T> pick(ranked: List<Pair<T, Float>>): Pick<T>? {
        val sorted = ranked.sortedByDescending { it.second }
        val top = sorted.firstOrNull() ?: return null
        if (top.second < MAYBE) return null
        val next = sorted.getOrNull(1)?.second ?: 0f
        return Pick(top.first, top.second, top.second >= SURE && (top.second - next >= GAP || top.second >= 0.97f))
    }
}
