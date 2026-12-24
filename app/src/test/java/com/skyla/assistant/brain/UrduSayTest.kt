package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class UrduSayTest {
    @Before fun load() {
        UrduSay.load(File("src/main/assets/say_ur.txt").readText(), File("src/main/assets/roman_urdu.tsv").readText())
        UrduSay.speaksScript = true
    }

    @Test fun deadlineKeepsNoEnglishDay() {
        val r = UrduSay.line("Added CN quiz, tomorrow at 10 AM.")
        assertNotNull(r)
        assertFalse(r!!.roman, r.roman.contains("tomorrow"))
    }

    @Test fun romanStartsWithACapital() {
        for (l in listOf("Calling Ali!", "Flashlight on!", "Alarm set for 7 AM tomorrow!", "Turning Wi-Fi on!")) {
            val r = UrduSay.line(l)
            assertNotNull(l, r)
            assertTrue(r!!.roman, !r.roman.first().isLowerCase())
            assertTrue(r.script, r.script.any { it in '\u0600'..'\u06FF' })
        }
    }

    @Test fun newRepliesHaveUrdu() {
        for (l in listOf(
            "Medicine time: Panadol.", "Did you take Panadol?", "Okay, I'll remind you to take Panadol every day at 8 AM and 9 PM.", "Panadol at 8 AM and 9 PM. Loprin at 10 PM. Next is Panadol at 8 AM.",
            "Sehri and iftar alarms are on. I'll wake you 45 minutes before sehri ends.", "Wake up for sehri! It ends at 5:47 AM.", "Ramadan should start around 8 February, about 45 days from now. The moon sighting decides the exact day.",
            "Ammi Abbu mode is on. Big buttons, one tap.", "Ali is calling.", "Calling for help. Press cancel if you're okay.", "No Pakistan match is on right now."
        )) {
            val r = UrduSay.line(l)
            println("LINE $l | ${r?.roman} | ${r?.script}")
            assertNotNull(l, r)
        }
    }

    @Test fun latinIsSpelledForTheUrduVoice() {
        assertEquals("ڈی اے اے", UrduSay.sound("DAA"))
        for (w in listOf("CN quiz", "Loprin", "Hozefa", "Kubernetes", "Zoom")) {
            println("LINE $w ${UrduSay.sound(w)}")
            assertTrue(w, UrduSay.sound(w).none { it in 'a'..'z' || it in 'A'..'Z' })
        }
    }

    @Test fun unknownTextIsLeftAlone() {
        assertEquals(null, UrduSay.line("The mitochondria convert glucose through oxidative phosphorylation."))
    }

    @Test fun rememberedTextIsUsed() {
        UrduSay.remember("Kal paanch baje milte hain", "کل پانچ بجے ملتے ہیں")
        assertEquals("کل پانچ بجے ملتے ہیں", UrduSay.line("Kal paanch baje milte hain")?.script)
    }
}
