package com.skyla.assistant.brain

object CallTalk {
    enum class Answer { YES, NO, UNSURE }

    private val no = Regex("\\b(nahi|nahin|nai|mat|no|nope|cut|kaat|kaato|kato|kat do|decline|reject|busy|band karo|rehne do|rehne|chhoro|chhor|choro|chor do|later|baad mein|baad|ignore|don'?t|dont|not)\\b")
    private val yes = Regex("\\b(haan|han|haa|ha|ji|jee|yes|yeah|yep|yup|uthao|utha|uthalo|uthado|utha lo|answer|pick up|pick it up|accept|receive|bilkul|okay|ok|sure|theek|baat karao|connect|le lo)\\b")

    fun decide(said: String): Answer {
        val t = said.lowercase().replace(Regex("[^a-z' ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty() || t.split(" ").size > 8) return Answer.UNSURE
        return if (no.containsMatchIn(t)) Answer.NO else if (yes.containsMatchIn(t)) Answer.YES else Answer.UNSURE
    }

    fun caller(title: String): String {
        val t = title.replace(Regex("[\\p{C}\\p{So}]"), "").trim().take(40)
        return if (t.isBlank() || t.count { it.isDigit() } > 5) "An unknown number" else t
    }

    private val whole = Regex("^(?:hands ?free (?:calls?|mode)|calls? (?:hands ?free|haath lagaye baghair)|(?:mere |meri )?calls? (?:ka naam batao|ka naam bataya karo|uthane ka poocho|poocha karo)|(?:announce|tell me) (?:my |who is )?(?:callers?|calls?|calling))(?: (on|off|on karo|off karo|band karo|chalao))?$")

    fun parse(t: String): Cmd? = whole.find(t)?.let { Cmd.CallHelp(!Regex("off|band").containsMatchIn(it.groupValues[1])) }
}
