package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class HeardModelTest {
    @Before fun load() = HeardModel.load(File("src/main/assets/models/heard.bin").inputStream())

    @Test fun phone_matches_the_trainer() {
        for ((heard, label, p) in listOf(
            Triple("darked and coro", "turn on the flashlight", 0.974f),
            Triple("Darch and corrup", "turn on the flashlight", 0.988f),
            Triple("Dart jalao", "turn on the flashlight", 0.999f),
            Triple("Darch galao", "turn on the flashlight", 0.976f),
            Triple("Right on Cardbo", "turn on the flashlight", 0.993f),
            Triple("Uncar talk", "turn on the flashlight", 0.970f),
            Triple("Jaza torch and Caribdo", "turn on the flashlight", 0.994f),
            Triple("Radarth and Carto", "turn on the flashlight", 0.987f),
            Triple("dark mandator", "turn off the flashlight", 0.990f),
            Triple("Carnkero", "turn off the flashlight", 0.933f),
            Triple("Le Banka do", "turn off the flashlight", 0.980f),
            Triple("nice bunk up door", "turn off the flashlight", 0.970f),
            Triple("Darka.", "turn off the flashlight", 0.930f),
            Triple("Thores of Kuru", "turn off the flashlight", 0.987f),
            Triple("Time yahua.", "what time is it", 1.000f)
        )) {
            val g = HeardModel.guess(SoundMatch.sounds(heard))!!
            assertEquals(heard, label, g.first)
            assertEquals(heard, p, g.second, 0.02f)
        }
    }

    @Test fun every_label_is_a_command() {
        for (l in listOf("turn on the flashlight", "read my whatsapp messages", "brightness up", "previous song")) assertTrue(CommandParser.parse(l) != null)
    }

    @Test fun off_never_becomes_on() {
        for (w in listOf("hotspot", "bluetooth", "wifi", "torch")) {
            val t = "$w off karo"
            val h = RomanUrdu.take(t, CommandParser.parse(t), RomanUrdu.translate(t))
            assertFalse(t, h?.english?.startsWith("turn on") == true)
        }
    }

    @Test fun everyday_sentences() {
        fun hear(t: String) = CommandParser.clean(t).let { c -> RomanUrdu.translate(c)?.english }
        assertEquals("set an alarm for 7:30 am tomorrow", hear("kal subah sarhe saat bje ka alarm laga do yaar"))
        assertEquals("message to azan saying main late ho jaunga", hear("zara azan ko msg kro ke main late ho jaunga"))
        assertEquals("navigate to nearest hospital", hear("bhai hospital ka rasta batao na"))
        assertEquals("set a timer for 2 hours", hear("do ghante ka timer lagao"))
        assertEquals("remind me tomorrow to fees jama karani hai", hear("kal yaad dilana ke fees jama karani hai"))
        assertEquals(null, hear("main ghar ja raha hoon"))
    }

    @Test fun reminders_keep_tomorrow() = assertEquals("buy milk", (CommandParser.parse("remind me tomorrow to buy milk") as Cmd.Reminder).text)

    @Test fun world_clock() {
        assertEquals(Cmd.Status("clock:london"), CommandParser.parse("what time is it in london"))
        assertEquals(Cmd.Status("time"), CommandParser.parse("what time is it"))
        assertEquals("Asia/Karachi", WorldClock.zone("Peshawar"))
        assertEquals("America/New_York", WorldClock.zone("new york"))
    }
}
