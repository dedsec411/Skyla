package com.skyla.assistant.brain

object Party {
    data class Ask(val q: String, val a: String)

    var truths: List<String> = emptyList()
        private set
    var dares: List<String> = emptyList()
        private set
    var quiz: List<Ask> = emptyList()
        private set
    var roasts: List<String> = emptyList()
        private set

    fun load(text: String) {
        val by = HashMap<String, MutableList<String>>()
        var at = ""
        for (l in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) if (l.startsWith("[")) at = l.trim('[', ']') else by.getOrPut(at) { mutableListOf() }.add(l)
        truths = by["sach"].orEmpty()
        dares = by["himmat"].orEmpty()
        roasts = by["roast"].orEmpty()
        quiz = by["quiz"].orEmpty().mapNotNull { l -> l.split("=>").takeIf { it.size == 2 }?.let { Ask(it[0].trim(), it[1].trim()) } }
    }

    data class Letter(val mark: String, val name: String, val sound: String)

    val letters = listOf(
        Letter("ا", "Alif", "الف"), Letter("ب", "Bay", "بے"), Letter("پ", "Pay", "پے"), Letter("ت", "Tay", "تے"), Letter("ج", "Jeem", "جیم"),
        Letter("چ", "Chay", "چے"), Letter("ح", "Hay", "حے"), Letter("خ", "Khay", "خے"), Letter("د", "Daal", "دال"), Letter("ر", "Ray", "رے"),
        Letter("ز", "Zay", "زے"), Letter("س", "Seen", "سین"), Letter("ش", "Sheen", "شین"), Letter("ص", "Suad", "صواد"), Letter("ع", "Ain", "عین"),
        Letter("غ", "Ghain", "غین"), Letter("ف", "Fay", "فے"), Letter("ق", "Qaaf", "قاف"), Letter("ک", "Kaaf", "کاف"), Letter("گ", "Gaaf", "گاف"),
        Letter("ل", "Laam", "لام"), Letter("م", "Meem", "میم"), Letter("ن", "Noon", "نون"), Letter("و", "Wao", "واؤ"), Letter("ہ", "Hay", "ہے"),
        Letter("ی", "Yay", "یے")
    )

    class Deck<T>(items: List<T>, private val rnd: kotlin.random.Random = kotlin.random.Random.Default) {
        private val all = items
        private var left = ArrayDeque<T>()
        fun next(): T? {
            if (all.isEmpty()) return null
            if (left.isEmpty()) left = ArrayDeque(all.shuffled(rnd))
            return left.removeFirst()
        }
    }

    private val games = mapOf(
        "truth" to Regex("truth (?:or|and|ya) dare|truth dare|sach (?:ya|aur) (?:himmat|dare)|sach himmat"),
        "quiz" to Regex("team quiz|party quiz|family quiz|quiz game"),
        "bait" to Regex("bait ?bazi|bayt ?bazi|bet ?bazi|baith ?bazi|shayari ka muqabla|sher o shayari"),
        "roast" to Regex("roast (?:battle|game|muqabla)|roast ka muqabla|jugat ?bazi")
    )
    private val frame = Regex("^(?:(?:chalo |let'?s |lets |start |play |open |khelo )*)(?:(?:party|dost|dosti|game night|mehfil)(?: (?:mode|night|time|game|games))|%s)(?: (?:on|shuru|shuru karo|khelte hain|khelo|khelein|kholo|lagao|chalao|karo|mode|game|khelna hai))*$".replace("%s", games.values.joinToString("|") { it.pattern }))

    fun parse(t: String): Cmd? {
        if (!frame.matches(t)) return null
        return Cmd.Party(games.entries.firstOrNull { it.value.containsMatchIn(t) }?.key.orEmpty())
    }
}
