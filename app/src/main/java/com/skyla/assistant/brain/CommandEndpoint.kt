package com.skyla.assistant.brain

/** A partial transcript can shorten the silence wait. Only final recognition executes. */
internal object CommandEndpoint {
    private val trailing = setOf(
        "to", "that", "saying", "say", "says", "for", "about", "at", "in", "on", "with", "my", "the", "a", "an", "and", "or",
        "but", "of", "by", "from", "is", "are", "note", "message", "text", "call", "open", "play", "search", "remind", "set",
        "send", "tell", "whatsapp", "called", "named", "me", "into", "than", "then", "so", "like", "until", "till", "write", "add"
    )

    private fun unfinished(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        if (t.endsWith(",") || t.endsWith("-")) return true
        val last = t.lowercase().trimEnd('.', '?', '!', ',').split(Regex("\\s+")).lastOrNull() ?: return false
        return last in trailing
    }

    private val exactLock = Regex("""lock(?: (?:the|my))? (?:phone|screen|device)""")
    private val opening = Regex("""(?:open|launch|start|go to|switch to) .+""")
    private val searching = Regex("""(?:search(?: for)?|google|look up) .+""")

    // Silero has already observed 250 ms of silence when it signals the end.
    // Keep the full configured delay for dictated answers and unfinished phrases.
    fun settled(pauseMs: Long, sinceSpeech: Long, sinceSound: Long, vadEnded: Boolean, answering: Boolean): Boolean {
        val credit = if (vadEnded && !answering && pauseMs <= 450L) 250L else 0L
        if (vadEnded && sinceSpeech >= pauseMs + 500L) return true
        return sinceSound >= 150L && sinceSpeech + credit >= pauseMs
    }

    fun plainEnglish(text: String): Boolean {
        val clean = CommandParser.clean(text)
        return clean.contains(' ') && !Hearing.isUrdu(clean) && RomanUrdu.translate(clean) == null && complete(clean)
    }

    fun complete(text: String): Boolean {
        val clean = CommandParser.clean(text)
        if (clean.isBlank()) return false
        val heard = RomanUrdu.translate(clean)
        if (heard != null && !heard.sure) return false
        return when (val cmd = CommandParser.parse(heard?.english ?: clean)) {
            is Cmd.Alarm -> cmd.time != null || cmd.inSeconds != null
            is Cmd.Timer -> cmd.seconds != null
            is Cmd.Flashlight -> cmd.on != null
            is Cmd.Toggle -> cmd.on != null
            is Cmd.OpenSettings, is Cmd.Camera, is Cmd.Status, Cmd.ShowAlarms -> true
            is Cmd.OpenApp, is Cmd.Weather, is Cmd.Call, is Cmd.WaCall -> heard != null
            else -> false
        }
    }

    fun pauseMs(raw: String, configured: Int, answering: Boolean = false): Long {
        val normal = configured.toLong().coerceIn(400L, 2500L)
        val text = CommandParser.clean(raw)
        if (text.isBlank()) return normal
        // A preposition can also be the final switch state, and WhatsApp is an app target.
        if (!answering && !raw.trimEnd().endsWith(',') && " and " !in text) {
            if (opening.matches(text) && text.endsWith(" whatsapp")) return minOf(normal, 280L)
            if (text.endsWith(" on")) {
                when (val cmd = CommandParser.parse(text)) {
                    is Cmd.Flashlight -> if (cmd.on == true) return 200L
                    is Cmd.Toggle -> if (cmd.on == true) return 250L
                    else -> Unit
                }
            }
        }
        if (unfinished(raw) || unfinished(text)) return maxOf(normal * 2, 1600L)
        // Preserve the complete wording of confirmations and dictated follow-ups.
        if (answering) return normal
        if (exactLock.matches(text)) return 150L
        if (searching.matches(text)) return minOf(normal, 380L)
        if (opening.matches(text) && " and " !in text) return minOf(normal, 280L)
        return when (val cmd = CommandParser.parse(text)) {
            is Cmd.Alarm -> if (cmd.time != null || cmd.inSeconds != null) 280L else minOf(normal, 450L)
            is Cmd.Timer -> if (cmd.seconds != null) 280L else normal
            is Cmd.Status -> 230L
            is Cmd.Flashlight -> if (cmd.on != null) 200L else normal
            is Cmd.Toggle -> if (cmd.on != null) 250L else normal
            is Cmd.Camera, Cmd.ShowAlarms, is Cmd.OpenSettings -> 280L
            else -> normal
        }
    }
}
