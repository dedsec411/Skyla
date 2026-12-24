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

    @Test fun unknownTextIsLeftAlone() {
        assertEquals(null, UrduSay.line("The mitochondria convert glucose through oxidative phosphorylation."))
    }

    @Test fun rememberedTextIsUsed() {
        UrduSay.remember("Kal paanch baje milte hain", "کل پانچ بجے ملتے ہیں")
        assertEquals("کل پانچ بجے ملتے ہیں", UrduSay.line("Kal paanch baje milte hain")?.script)
    }
}
