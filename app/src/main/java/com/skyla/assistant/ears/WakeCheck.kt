package com.skyla.assistant.ears

object WakeCheck {
    const val STRICT = "▁S K Y LA :1.0 #0.5 @SURE1/▁S K Y ▁LOVE :1.0 #0.5 @SURE2/▁S K Y LO :1.0 #0.5 @SURE3"
    private const val AGAIN_MS = 8000L

    private val near = Regex(
        "s?[ckgqt]+[hu]?(?:ay?e?|ai|y|uy|ye|ey|ei|au|ia|aeo|aiy)l+h?(?:a|o|u|er|$)" +
            "|s+[ckgq]+[hu]?[ay][aeiouyr]{0,2}l" +
            "|s[ckgt][aiyeu]*$" +
            "|skyl"
    )

    fun like(text: String): Boolean {
        val t = text.lowercase().filter { it in 'a'..'z' }
        return t.isNotEmpty() && near.containsMatchIn(t.takeLast(18))
    }

    fun repeated(lastRefused: Long, now: Long) = lastRefused > 0 && now - lastRefused in 0..AGAIN_MS
}
