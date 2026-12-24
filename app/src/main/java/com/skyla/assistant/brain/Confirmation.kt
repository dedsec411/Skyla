package com.skyla.assistant.brain

/** Check the entire reply before ASR corrections or polite-prefix removal. */
object Confirmation {
    private val affirmative = Regex(
        """(?:(?:hey )?skyla[, ]+)?(?:yes|yeah|yep|yup|sure|ok|okay|confirm|go ahead|do it|haan bhej do|bhej do|haan kar do|haan karo|haan ji|han ji|ji haan|ji han|haan|han|ji)(?: please)?[.!]*"""
    )

    fun approved(raw: String) = affirmative.matches(raw.lowercase().trim().replace(Regex("""\s+"""), " "))
}
