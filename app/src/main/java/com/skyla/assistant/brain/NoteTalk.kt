package com.skyla.assistant.brain

object NoteTalk {
    private val clock = Regex("\\b(?:(aaj|kal) )?(?:(subah|dopehar|shaam|raat)(?: ko| ke)? )?(?:(sarhe|sawa|paune) )?(\\d{1,2}|ek|aik|do|teen|chaar|char|paanch|panch|chay|chhe|saat|aath|nau|das|gyarah|barah) baje\\b")

    data class Moment(val said: String, val english: String)

    fun moments(roman: String): List<Moment> {
        val t = UrduGrammar.tidy(roman.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim())
        return clock.findAll(t).mapNotNull { m -> UrduGrammar.follow(m.value)?.let { Moment(m.value, it) } }.distinctBy { it.english }.take(3).toList()
    }

    fun around(roman: String, said: String): String {
        val w = UrduGrammar.tidy(roman.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim())
        val i = w.indexOf(said)
        if (i < 0) return said
        val before = w.substring(0, i).trim().split(" ").filter { it.isNotEmpty() }.takeLast(4)
        val after = w.substring(i + said.length).trim().split(" ").filter { it.isNotEmpty() }.take(6)
        return (before + said + after).joinToString(" ")
    }
}
