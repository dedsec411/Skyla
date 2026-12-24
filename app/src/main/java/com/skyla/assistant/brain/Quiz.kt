package com.skyla.assistant.brain

import kotlin.random.Random

object Quiz {
    data class Card(val ask: String, val answer: String, val from: String)

    private val filler = setOf("the", "a", "an", "is", "are", "was", "were", "of", "in", "on", "to", "and", "or", "that", "which", "this", "these", "those", "it", "its", "by", "for", "with", "as", "at", "from", "be", "been", "has", "have", "had", "can", "may", "will", "used", "using", "called", "known", "each", "every", "between", "into", "their", "there", "than", "then", "also", "both", "such", "when", "where", "while", "more", "most", "some", "other", "one", "two", "first", "only", "not", "they", "you", "we", "he", "she", "his", "her", "ka", "ki", "ke", "hai", "hain", "ko", "se", "mein", "aur", "ye", "yeh", "wo", "jo", "example", "different", "important", "many", "data")
    private val means = Regex("^(?:the |an? )?([A-Za-z][A-Za-z0-9 ()/+-]{1,45}?) (?:is|are|means|refers to|is defined as|is called) ((?:an? |the )?[a-z].{12,160})$", RegexOption.IGNORE_CASE)
    private val colon = Regex("^[-•*\\d.) ]*([A-Za-z][A-Za-z0-9 ()/+-]{1,45}?) ?(?::|=|–| - ) ?(.{8,160})$")

    fun sentences(notes: String): List<String> = notes.replace("\r", "").split(Regex("\\n+|(?<=[.!?]) +")).map { it.trim().trimEnd('.', ';', ',') }.filter { it.length in 12..220 }

    fun cards(notes: String, count: Int = 8, random: Random = Random.Default): List<Card> {
        val all = sentences(notes)
        val freq = all.flatMap { words(it) }.groupingBy { it }.eachCount()
        val out = mutableListOf<Card>()
        for (s in all) {
            val d = colon.find(s) ?: means.find(s)?.takeIf { m -> m.groupValues[1].lowercase().split(" ").let { it.size <= 4 && it.first() !in filler } }
            if (d != null) {
                val term = d.groupValues[1].trim()
                val meaning = d.groupValues[2].trim()
                if (meaning.split(" ").size >= 3 && !meaning.contains(term, true)) {
                    out.add(Card("Which term means: $meaning?", term, s))
                    continue
                }
            }
            val pick = Regex("\\b\\d+(?:\\.\\d+)?%?").find(s)?.value?.takeIf { it.length <= 6 && s.split(" ").size >= 6 }
                ?: words(s).filter { it.length >= 5 }.maxByOrNull { w -> w.length + (if (Regex("\\b${Regex.escape(w)}\\b", RegexOption.IGNORE_CASE).find(s)?.value?.first()?.isUpperCase() == true) 4 else 0) - 2 * (freq[w] ?: 1) } ?: continue
            if (s.split(" ").size < 6) continue
            val hidden = s.replaceFirst(Regex("(?<![\\w])${Regex.escape(pick)}(?![\\w])", RegexOption.IGNORE_CASE), "blank")
            if (hidden != s) out.add(Card("Fill the blank: $hidden.", pick, s))
        }
        return out.distinctBy { it.answer.lowercase() }.shuffled(random).take(count)
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^a-z0-9+-]+")).filter { it.length > 2 && it !in filler }

    private val digits = mapOf("zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10")

    fun right(card: Card, said: String): Boolean {
        val s = " " + Words.normalizeNumbers(said.lowercase()).replace(Regex("[^a-z0-9.% ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        val a = card.answer.lowercase()
        if (a.first().isDigit()) return Regex("(?<![\\d.])${Regex.escape(a.trimEnd('%'))}(?![\\d.])").containsMatchIn(s) || digits[s.trim()] == a
        val want = a.replace(Regex("\\(.*?\\)"), " ").split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() && it !in filler }.ifEmpty { listOf(a) }
        val got = s.trim().split(" ")
        val joined = got.joinToString("")
        val hits = want.count { w -> got.any { it == w || w.length > 3 && SoundMatch.similarity(it, w) >= 0.74f } || w.length > 5 && w in joined }
        if (hits * 3 >= want.size * 2) return true
        val short = want.map { it.first() }.joinToString("")
        return want.size > 1 && got.joinToString("") == short || SoundMatch.similarity(s.trim(), a) >= 0.76f
    }

    fun parse(t: String): Cmd? = when {
        Regex("^(?:quiz me|test me|take my quiz|start (?:a |my |the )?quiz|start quiz|mera quiz lo|meri quiz lo|quiz lo|quiz shuru karo|mera test lo|test lo|mujh se sawal poocho|mujhse sawal poocho|sawal poocho|ask me questions)(?: (?:on|from|about|in) (?:my )?(.+))?$").containsMatchIn(t) -> Cmd.Study("quiz")
        Regex("^(?:(?:scan|read|add|import) (?:my )?(?:timetable|time table|schedule)|(?:mera )?(?:timetable|time table) (?:scan karo|add karo|parho|lagao)|timetable ki (?:photo|tasveer) (?:lo|lagao))$").matches(t) -> Cmd.Study("timetable")
        Regex("^(?:(?:open|show|add) (?:my )?study notes|study notes|student mode(?: on| kholo)?|mere study notes(?: kholo| dikhao)?)$").matches(t) -> Cmd.Study("open")
        else -> null
    }
}
