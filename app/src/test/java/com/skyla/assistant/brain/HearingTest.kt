package com.skyla.assistant.brain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class HearingTest {
    @Before fun load() = Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
    @After fun reset() = Devanagari.load("")

    @Test fun script_becomes_roman() {
        assertEquals("ammi ko call karo", Devanagari.roman("अम्मी को कॉल करो"))
        assertEquals("torch band karo", Devanagari.roman("टॉर्च बंद करो"))
        assertEquals("subah saat baje ka alarm lagao", Devanagari.roman("सुबह सात बजे का अलार्म लगाओ"))
        assertEquals("hozefa ko whatsapp par call karo", Devanagari.roman("हुज़ैफ़ा को व्हाट्सएप पर कॉल करो"))
        assertEquals("main late ho jaunga", Devanagari.roman("मैं लेट हो जाऊँगा"))
    }

    @Test fun small_slips_are_repaired() {
        assertEquals("spotify kholo", Devanagari.repair("spotifai kholo"))
        assertEquals("bluetooth band karo", Devanagari.repair("blu tuth band karo"))
        assertEquals("halid ko call karo", Devanagari.repair("halid ko call karo"))
    }

    @Test fun language_is_told_apart() {
        for (t in listOf("torch on karo", "mausam kaisa hai", "shukriya", "bilal ko message karo", "main ghar pohanch gaya hoon")) assertTrue(t, Hearing.isUrdu(t))
        for (t in listOf("open the camera", "what time is it", "call my brother", "do not disturb", "turn on the light", "band", "main menu", "")) assertFalse(t, Hearing.isUrdu(t))
    }

    @Test fun the_right_ear_wins() {
        assertEquals("mausam kaisa hai", Hearing.choose("Muslim Kesar", "mausam kaisa hai", false))
        assertEquals("What time is it", Hearing.choose("What time is it", "what taim ij it", false))
        assertEquals("main late ho jaunga", Hearing.choose("Main later junga", "main late ho jaunga", true))
        assertEquals("Open the calculator", Hearing.choose("Open the calculator", "opankha ke werar", false))
        assertEquals("open YouTube", Hearing.choose("open YouTube", "", false))
    }

    @Test fun a_lost_first_letter_is_asked_about() {
        val people = listOf("Zeeshan", "Talha", "Saima", "Taimoor", "Bilal", "Sana")
        fun pick(q: String) = SoundMatch.pick(people.map { it to SoundMatch.name(q, it) })!!
        assertEquals("Talha", pick("alha").item)
        assertFalse(pick("alha").sure)
        assertEquals("Saima", pick("taima").item)
        assertFalse(pick("taima").sure)
        assertTrue(pick("bilal").sure)
    }

    @Test fun slips_from_a_real_voice() {
        assertEquals("sir usama ko message karo ke quiz kab hai", Devanagari.repair("sir usama ko maisejej karo ke kwaiz kab hai"))
        assertEquals("kal nau baje mujhe yaad dilana ke quiz hai", Devanagari.repair("kal nau baje mujhe yaad dilana hai ke kwaiz hai"))
        assertEquals("linkedin chalao", Devanagari.repair("likadang chalao"))
        assertEquals("easypaisa kholo", Devanagari.repair("mazi paisa kholo"))
        assertEquals("swat", UrduGrammar.city("jawat"))
    }

    @Test fun cities_are_matched_and_other_places_left_alone() {
        assertEquals("quetta", UrduGrammar.city("sweta"))
        assertEquals("mardan", UrduGrammar.city("adan"))
        assertEquals("peshawar", UrduGrammar.city("pishawar"))
        for (p in listOf("hayatabad", "saddar", "swat", "chitral", "warsak road", "board bazar", "islamia college", "fast university", "karkhano market", "tehkal", "gulbahar", "kohat road", "deans trade center")) assertEquals(p, UrduGrammar.city(p))
    }

    @Test fun names_use_the_ear_that_matches_a_contact() {
        val contact = { q: String -> SoundMatch.name(q, "Hozefa") }
        assertEquals("call hozefa", Hearing.choose("Call Joseph", "call hozefa", false, contact))
        assertEquals("Call Hozefa", Hearing.choose("Call Hozefa", "call josef", false, contact))
    }

    @Test fun aRepeatedLineIsForHer() {
        assertTrue(Hearing.repeats("ammi ka number dikhao", "ammi ka number dikhao"))
        assertTrue(Hearing.repeats("play some coke studio", "play coke studio"))
        assertFalse(Hearing.repeats("he scored in the last over", "ammi ka number dikhao"))
        assertFalse(Hearing.repeats(null, "ammi ka number dikhao"))
    }

    @Test fun plainEnglishSkipsTheUrduEar() {
        for (t in listOf("set a timer for ten minutes", "turn on the flashlight", "set an alarm for 7 am")) assertTrue(t, CommandEndpoint.plainEnglish(t))
        for (t in listOf("torch on karo", "subah saat baje ka alarm lagao", "the shaan gogal garo", "call ali", "on")) assertFalse(t, CommandEndpoint.plainEnglish(t))
    }
}
