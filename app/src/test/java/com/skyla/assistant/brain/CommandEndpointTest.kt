package com.skyla.assistant.brain

import org.junit.Assert.*
import org.junit.Test

class CommandEndpointTest {
    private fun delay(text: String) = CommandEndpoint.pauseMs(text, 750)

    @Test fun completeCommandsUseAShortPause() {
        for (text in listOf("lock my phone", "open Google Maps", "set an alarm for seven am",
            "search for train times", "turn off the flashlight", "what time is it",
            "open WhatsApp", "turn the flashlight on")) {
            assertTrue(text, delay(text) in 100L..400L)
        }
        assertTrue(delay("set alarm") < 750L)
    }

    @Test fun silenceBeforeTheLastTranscriptCountsOnlyForCompletedCommands() {
        val alarm = delay("set an alarm for seven thirty in the morning")
        assertTrue(alarm <= 400L)
        assertTrue(CommandEndpoint.settled(alarm, 160, 160, true, false))
        assertFalse(CommandEndpoint.settled(alarm, 160, 160, false, false))
        assertFalse(CommandEndpoint.settled(alarm, 500, 40, true, false))
        assertFalse(CommandEndpoint.settled(750, 650, 650, true, true))
        assertFalse(CommandEndpoint.settled(1600, 1500, 1500, true, false))
    }

    @Test fun incompleteQueriesAndDictationKeepTimeToFinish() {
        for (text in listOf("open", "open the", "set an alarm for", "search for", "search for cats on", "send Ali a message saying")) {
            assertTrue(text, delay(text) >= 1600L)
        }
        assertEquals(750L, delay("take a note buy milk"))
        assertEquals(750L, CommandEndpoint.pauseMs("lock my phone", 750, answering = true))
        assertEquals(750L, CommandEndpoint.pauseMs("yes", 750, answering = true))
    }
}
