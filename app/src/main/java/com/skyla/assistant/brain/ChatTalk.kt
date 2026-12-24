package com.skyla.assistant.brain

object ChatTalk {
    sealed class Answer {
        object Yes : Answer()
        object No : Answer()
        object Next : Answer()
        object Again : Answer()
        data class Say(val body: String) : Answer()
        object Other : Answer()
    }

    private val link = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
    private val latin = Regex("[A-Za-z0-9]")

    fun speakable(raw: String, limit: Int = 220): String {
        val text = raw.replace(link, "a link").replace(Regex("\\s+"), " ").trim()
        val letters = text.count { it.isLetter() }
        val foreign = text.count { it.isLetter() && it.code > 0x024F }
        if (letters > 0 && foreign * 2 > letters && UrduSay.reads(text)) return if (text.length <= limit) text else text.take(limit).substringBeforeLast(' ')
        if (letters > 0 && foreign * 2 > letters) return "something in another script, so I can't read it out"
        val plain = text.filter { it.code <= 0x024F || it == '’' || it == '‘' || it == '“' || it == '”' || it == '…' }.replace(Regex("[*_~`]"), "").replace(Regex("\\s+"), " ").trim()
        if (!latin.containsMatchIn(plain)) return if (text.isBlank()) "an empty message" else "just an emoji"
        if (plain.length <= limit) return plain
        return plain.take(limit).substringBeforeLast(' ') + ", and more"
    }

    fun script(chat: String, group: Boolean, lines: List<Pair<String, String>>): String {
        val shown = lines.takeLast(3)
        val extra = lines.size - shown.size
        val each = if (shown.size == 1) 220 else 110
        val lead = if (extra > 0) "${lines.size} messages. The last ${shown.size}. " else ""
        val where = speakable(chat, 40)
        if (!group) return lead + "$where says: " + shown.joinToString(". ") { speakable(it.second, each) } + "."
        return lead + "In $where, " + shown.joinToString(". ") { "${speakable(it.first, 30)} says: ${speakable(it.second, each)}" } + "."
    }

    private val body = Regex("^(?:reply|respond|say|tell (?:him|her|them)|write)(?: back)?(?: (?:that|saying|with|and say))? (.+)$", RegexOption.IGNORE_CASE)
    private val open = Regex("^(reply|reply back|reply to (him|her|them|it|this)|respond|yes reply|jawab do|haan jawab do)$")
    private val no = Regex("^(no|nope|nah|no thanks|no thank you|nothing|not now|later|ignore( it)?|don't( reply)?|do not reply|cancel|stop|never ?mind|nahi|nahin|rehne do|mat karo|that's all|thanks|thank you|okay thanks)$")
    private val next = Regex("^(next|skip|next one|the next one|next message|agla)$")
    private val again = Regex("^(repeat|repeat that|again|say again|say that again|read it again|read that again|what|what did (he|she|they) say)$")

    fun answer(raw: String): Answer {
        val t = raw.lowercase().trim().trimEnd('.', '!', '?').replace(Regex("[,;]"), " ").replace(Regex("\\s+"), " ").trim()
        return when {
            open.matches(t) || Confirmation.approved(t) -> Answer.Yes
            next.matches(t) -> Answer.Next
            again.matches(t) -> Answer.Again
            no.matches(t) -> Answer.No
            else -> body.find(raw.trim().replace(Regex("^(yes|yeah|haan|okay|ok)[, ]+", RegexOption.IGNORE_CASE), ""))?.let { Answer.Say(it.groupValues[1].trim()) } ?: Answer.Other
        }
    }

    fun title(raw: String): String = raw.replace(Regex("\\s*\\(\\d+ (new )?messages?\\)\\s*:?"), "").trim().trimEnd(':').trim()
}
