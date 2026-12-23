package com.skyla.assistant.brain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationTest {
    @Test fun acceptsExplicitConsent() {
        for (s in listOf("Yes!", "okay", "go ahead", "Skyla, yes.", "haan", "Ji", "Yes please"))
            assertTrue(s, Confirmation.approved(s))
    }
    @Test fun refusesNegationAndAmbiguity() {
        for (s in listOf("", "no", "don't send", "no don't call", "please do not post", "cancel",
            "never mind", "send", "call", "yes but wait", "do it later", "yes?", "yes no", "not now",
            "no Skyla yes", "okay cancel", "yes to someone else", "Skyla don't do it"))
            assertFalse(s, Confirmation.approved(s))
    }
}
