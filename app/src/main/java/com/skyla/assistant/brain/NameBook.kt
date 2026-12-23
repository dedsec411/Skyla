package com.skyla.assistant.brain

object NameBook {
    private const val KEEP = 6
    @Volatile private var book: Map<String, List<String>> = emptyMap()
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        book = text.lines().mapNotNull { l ->
            val parts = l.split("\t")
            if (parts.size < 2) null else parts[0] to parts.drop(1)
        }.toMap()
    }

    val known: Map<String, List<String>> get() = book

    private val common = setOf("him", "her", "them", "me", "you", "it", "home", "back", "someone", "again", "now", "the", "this", "that", "yes", "no", "okay")

    @Synchronized fun learn(name: String, heard: String, others: Collection<String>): Boolean {
        val said = heard.lowercase().trim()
        if (said in common || SoundMatch.sounds(said).length < 3) return false
        val own = SoundMatch.name(said, name)
        if (others.any { it != name && SoundMatch.name(said, it).let { s -> s >= 0.9f && s > own } }) return false
        if (book.any { (k, v) -> k != name && k.substringBefore(":", "") == name.substringBefore(":", "") && v.any { SoundMatch.sounds(it) == SoundMatch.sounds(said) } }) return false
        val old = book[name].orEmpty().filter { SoundMatch.sounds(it) != SoundMatch.sounds(said) }
        if (name.contains("\t") || name.contains("\n")) return false
        put(book + (name to (listOf(said) + old).take(KEEP)))
        return true
    }

    @Synchronized fun forget(name: String) = put(book - name)

    private fun put(next: Map<String, List<String>>) {
        book = next
        save(next.entries.joinToString("\n") { (k, v) -> (listOf(k) + v).joinToString("\t") })
    }

    fun score(query: String, name: String): Float {
        val list = book[name] ?: return 0f
        return list.maxOf { SoundMatch.similarity(query, it) }.let { if (it >= 0.999f) 0.96f else it * 0.92f }
    }

    fun learnPhrase(english: String, heard: String) = learn("say:$english", heard, emptyList())

    fun phrase(heard: String): String? {
        val said = SoundMatch.sounds(heard)
        if (said.length < 4) return null
        return book.entries.filter { it.key.startsWith("say:") }
            .map { (k, v) -> k.removePrefix("say:") to v.maxOf { SoundMatch.nearness(said, SoundMatch.sounds(it)) } }
            .maxByOrNull { it.second }?.takeIf { it.second >= 0.93f }?.first
    }

    fun extract(raw: String): String {
        val t = CommandParser.clean(raw)
        for (s in listOf(t) + SoundMatch.repairs(t)) {
            val c = CommandParser.parse(s)
            if (c is Cmd.Call && c.who.isNotBlank()) return c.who
            if (c is Cmd.WaCall && c.who.isNotBlank()) return c.who
        }
        RomanUrdu.translate(t, person = { 0.7f })?.let { h ->
            (CommandParser.parse(h.english) as? Cmd.Call)?.let { return it.who }
        }
        val words = t.split(" ")
        return if (words.size > 1) words.drop(1).joinToString(" ") else t
    }
}
