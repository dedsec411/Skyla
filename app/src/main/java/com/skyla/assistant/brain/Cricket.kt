package com.skyla.assistant.brain

object Cricket {
    data class Score(val inning: String, val runs: Int, val wickets: Int, val overs: String)
    data class Match(val name: String, val teams: List<String>, val status: String, val scores: List<Score>, val started: Boolean, val ended: Boolean)

    private val asks = Regex("^(?:(?:aaj |abhi |live |ka |ke )*)?(?:(.+?) (?:ka |ki |ke |match ka )?)?(?:cricket |match |live )*(?:score|scores)(?: kya hai| kya hua| kya hua hai| kitna hai| batao| bata do| sunao)?$")
    private val english = Regex("^(?:what'?s|what is|tell me|show me|check|give me)?(?: the)?(?: live| latest| current)?(?: cricket)?(?: (.+?))?(?: match| cricket)? scores?(?: (?:of|for) (.+))?$")
    private val state = Regex("^(?:(.+?) ka )?match (?:kya hua|kaun jeeta|kon jeeta|ka kya hua|kab hai)$|^who(?:'s| is)? (?:winning|won)(?: the (?:match|cricket))?$|^(?:cricket|match) (?:batao|sunao|update)$")
    private val sides = mapOf("pak" to "Pakistan", "ind" to "India", "eng" to "England", "aus" to "Australia", "nz" to "New Zealand", "sa" to "South Africa", "sl" to "Sri Lanka", "ban" to "Bangladesh", "wi" to "West Indies", "afg" to "Afghanistan")
    private val word = Regex("\\b(cricket|match|score|scores)\\b")

    fun parse(t: String): Cmd? {
        if (!word.containsMatchIn(t) || Regex("\\b(credit|film|test score|exam|quiz|football|fifa|hockey|movie|music|high score)\\b").containsMatchIn(t)) return null
        state.find(t)?.let { return Cmd.Cricket(team(it.groupValues[1])) }
        english.find(t)?.let { return Cmd.Cricket(team(it.groupValues[1].ifEmpty { it.groupValues[2] })) }
        asks.find(t)?.let { return Cmd.Cricket(team(it.groupValues[1])) }
        return null
    }

    private fun team(raw: String): String = raw.replace(Regex("\\b(the|live|cricket|match|aaj|abhi|ka|ke|ki|today|today's|latest|current)\\b"), " ").replace(Regex("\\s+"), " ").trim().let { sides[it] ?: it }

    fun pick(all: List<Match>, team: String): Match? {
        val wanted = team.ifBlank { "Pakistan" }
        val mine = all.filter { m -> m.teams.any { SoundMatch.name(wanted, it) >= 0.75f || it.contains(wanted, true) } }
        val order = compareByDescending<Match> { it.started && !it.ended }.thenByDescending { it.ended }
        return mine.sortedWith(order).firstOrNull() ?: if (team.isBlank()) all.sortedWith(order).firstOrNull { it.started } else null
    }

    fun say(m: Match): String {
        val parts = m.scores.takeLast(2).map { s -> "${s.inning.replace(Regex("(?i) inning.*$"), "")} ${s.runs} for ${s.wickets} in ${s.overs} overs" }
        val vs = m.teams.take(2).joinToString(" against ")
        return "$vs. " + (if (parts.isEmpty()) "" else parts.joinToString(", ") + ". ") + m.status.trim().trimEnd('.') + "."
    }
}
