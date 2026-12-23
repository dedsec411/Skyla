package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundMatchTest {
    private val people = listOf("Azan", "Hozefa", "Daniyal", "Wasiq", "Afrasiyab", "Zainab", "Usama", "Abdullah Hussain", "Warda", "Ammi", "Abbu", "Bilal", "Hamza", "Sami", "Sana", "Asad", "Saad")
    private val apps = listOf("Daraz", "Easypaisa", "JazzCash", "Snapchat", "CapCut", "PUBG MOBILE", "Meezan Bank", "WhatsApp", "Instagram", "Notes", "Maps")

    private fun best(q: String, pool: List<String>) = SoundMatch.pick(pool.map { it to SoundMatch.name(q, it) })

    private fun heard(raw: String): Pair<String?, Boolean> {
        val clean = CommandParser.clean(raw)
        return (listOf(clean) + SoundMatch.repairs(clean)).mapNotNull {
            when (val c = CommandParser.parse(it)) {
                is Cmd.Call -> best(c.who, people)
                is Cmd.WaCall -> best(c.who, people)
                is Cmd.Sms -> best(c.who, people)
                is Cmd.WhatsApp -> best(c.who, people)
                is Cmd.OpenApp -> best(c.name, apps)
                else -> null
            }
        }.maxByOrNull { it.score }?.let { it.item to it.sure } ?: (null to false)
    }

    @Test fun mishearings_find_the_right_name() {
        mapOf(
            "Paul Abu" to "Abbu", "Call Amy" to "Ammi", "Call as an on WhatsApp" to "Azan", "Message Daniel saying I am outside" to "Daniyal",
            "Video call Yuzama on WhatsApp" to "Usama", "Paul Sainab" to "Zainab", "Cole Abduler Hosing" to "Abdullah Hussain",
            "Open Daras" to "Daraz", "Open Jaz cache" to "JazzCash", "Open Cap cut" to "CapCut", "Open pub mobile" to "PUBG MOBILE", "Open Ease Pesa" to "Easypaisa"
        ).forEach { (said, want) -> assertEquals(said, want, heard(said).first) }
    }

    @Test fun fragments_and_strangers_are_never_sure() {
        for (said in listOf("Hola's an onwards app", "Call Zen", "Call Sain", "Call Christopher", "Open terrors", "Call it")) assertFalse(said, heard(said).second)
    }

    @Test fun exact_names_are_sure() {
        for (n in people) assertTrue(n, best(n, people)!!.let { it.item == n && it.sure })
        assertNotNull(best("abdullah", people))
    }

    @Test fun ordinary_commands_need_no_repair() {
        for (t in listOf("what time is it", "turn on the flashlight", "set a timer for two minutes", "play some music")) assertTrue(SoundMatch.repairs(t).isEmpty())
    }
}
