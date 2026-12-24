package com.skyla.assistant.ears

import com.skyla.assistant.brain.CommandEndpoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WakeWordsTest {
    private val pieces = File("src/main/assets/models/kws/tokens.txt").readLines().map { it.substringBeforeLast(' ') }.toSet()

    @Test fun every_spelling_uses_known_pieces() {
        for (s in listOf(0f, 0.65f, 1f)) for (line in WakeWords.list(s).split("/")) {
            val parts = line.split(" ")
            assertTrue(line, parts.filter { it[0] !in ":#@" }.all { it in pieces })
            assertTrue(line, parts.first { it[0] == '#' }.drop(1).toFloat() in 0.04f..0.6f)
            assertTrue(line, parts.last().startsWith("@"))
        }
    }

    @Test fun noise_cannot_hold_a_finished_command_open() {
        assertTrue(CommandEndpoint.settled(750, 1300, 0, true, false))
        assertFalse(CommandEndpoint.settled(750, 1000, 0, true, false))
        assertFalse(CommandEndpoint.settled(750, 5000, 0, false, false))
    }

    @Test fun finished_commands_are_recognised_early() {
        for (t in listOf("torch on karo", "torch band karo", "youtube kholo", "das minute ka timer lagao", "ammi ko call karo", "peshawar ka mausam kaisa hai")) assertTrue(t, CommandEndpoint.complete(t))
        for (t in listOf("", "ammi ko", "hozefa ko message karo", "kal subah saat baje ka", "hozefa ko message karo ke main", "open", "call bilal", "note likho")) assertFalse(t, CommandEndpoint.complete(t))
    }
}
