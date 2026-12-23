package com.skyla.assistant.brain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomanUrduTest {
    private val people = listOf("Azan", "Hozefa", "Daniyal", "Zainab", "Usama", "Ammi", "Abbu", "Bilal", "Hamza", "Sana", "Sami")
    private val apps = listOf("WhatsApp", "Instagram", "Facebook", "Calculator", "Notes", "Maps")

    private fun best(q: String, pool: List<String>) = pool.maxOf { SoundMatch.name(q, it) }
    private fun hear(raw: String): RomanUrdu.Heard? {
        val t = CommandParser.clean(raw)
        return RomanUrdu.take(t, CommandParser.parse(t), RomanUrdu.translate(t, { best(it, people) }, { best(it, apps) }))
    }

    @After fun reset() = NameBook.load("") {}

    @Test fun every_target_is_a_real_command() {
        for (e in RomanUrdu.canonical()) assertNotNull(e, CommandParser.parse(e))
    }

    @Test fun written_phrases_map_to_themselves() {
        for ((said, want) in RomanUrdu.spoken()) assertEquals(said, want, RomanUrdu.translate(said)?.english)
    }

    @Test fun mangled_speech_is_understood() {
        mapOf(
            "Avas Kamkaru" to "volume down",
            "Roshni Kamcaro" to "brightness down", "Ghana Banda Karo" to "pause the music", "Bluetooth Bandhikaro" to "turn off bluetooth"
        ).forEach { (raw, want) -> assertEquals(raw, want, hear(raw)?.english) }
        assertEquals(Cmd.Status("battery"), CommandParser.parse("battery kidney hair"))
        assertEquals(true, (CommandParser.parse("torch on caro") as Cmd.Flashlight).on)
    }

    @Test fun typed_messages_keep_their_words() {
        assertEquals("message to bilal saying main aa raha hoon", RomanUrdu.translate("bilal ko message karo ke main aa raha hoon")?.english)
        assertEquals("call ammi on whatsapp", RomanUrdu.translate("ammi ko whatsapp par call karo")?.english)
    }

    @Test fun english_is_left_alone() {
        for (t in listOf("he said he would come tomorrow", "my friend called me yesterday", "turn on dark mode", "call my brother", "let me think about it",
            "the battery is dying", "what's the capital of france", "play the next song", "lock the screen", "she told me to call her later")) assertNull(t, hear(t))
    }

    @Test fun close_calls_are_checked_first() {
        assertFalse(hear("Zenophu Kalkaro")?.sure ?: false)
        assertFalse(hear("Samalko Phon Karo")?.sure ?: false)
    }

    @Test fun learned_names_and_phrases_stick() {
        var saved = ""
        NameBook.load("") { saved = it }
        assertTrue(NameBook.learn("Hozefa", "galjosa", people))
        assertTrue(NameBook.learnPhrase("turn on the flashlight", "dodge on kara"))
        NameBook.load(saved) {}
        assertTrue(NameBook.score("galjosa", "Hozefa") >= SoundMatch.SURE)
        assertEquals("turn on the flashlight", hear("dodge on kara")?.english)
        NameBook.forget("Hozefa")
        assertEquals(0f, NameBook.score("galjosa", "Hozefa"), 0f)
    }

    @Test fun a_name_cannot_steal_someone_elses() {
        NameBook.load("") {}
        assertFalse(NameBook.learn("Ammi", "sana", people))
        assertFalse(NameBook.learn("Ammi", "him", people))
        assertTrue(NameBook.learn("Ammi", "amigo", people))
        assertFalse(NameBook.learn("Azan", "amigo", people))
    }

    @Test fun urdu_yes_needs_the_whole_reply() {
        assertTrue(Confirmation.approved("haan ji"))
        assertFalse(Confirmation.approved("haan lekin baad mein"))
    }
}
