package com.skyla.assistant.brain

import com.skyla.assistant.live.EchoGate
import com.skyla.assistant.voice.ReadyVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpeedTest {
    private val apps = setOf("whatsapp", "instagram", "youtube", "camera", "daraz", "chrome")
    private fun app(n: String) = if (n in apps) 1f else 0f
    private fun quick(t: String) = Reflex.sure(t, ::app)

    @Test fun fixed_commands_act_at_once() {
        assertEquals(Cmd.Flashlight(true), quick("torch on karo"))
        assertEquals(Cmd.Flashlight(true), quick("torch on"))
        assertEquals(Cmd.Flashlight(false), quick("torch band karo"))
        assertEquals(Cmd.Toggle("wifi", false), quick("yaar wifi band karo"))
        assertEquals(Cmd.OpenApp("whatsapp"), quick("whatsapp kholo"))
        for (t in listOf("awaz kam karo", "awaz barhao", "brightness barhao", "phone silent karo", "gana chalao", "agla gana", "screenshot lo", "chup ho jao", "time kya hua hai", "battery kitni hai", "wapis jao"))
            assertTrue(t, quick(t) != null)
    }

    @Test fun anything_that_needs_care_waits_for_the_big_ear() {
        for (t in listOf(
            "ammi ko call karo", "ali ko message karo ke main aa raha hoon", "subah saat baje ka alarm lagao", "bees minute ka timer lagao",
            "torch", "whatsapp", "kholo", "karachi ka mausam kaisa hai", "zeeshan kholo", "easypaisa kholo aur ali ko paise bhejo", "mere message parho", "torch ko dekho yaar", ""
        )) assertNull(t, quick(t))
    }

    @Test fun calls_are_quick_only_when_she_asks_first() {
        val people = { n: String -> if (n == "ammi" || n == "bilal khan") 1f else 0.6f }
        assertEquals("ammi", (Reflex.sure("ammi ko call karo", ::app, people) as Cmd.Call).who)
        assertTrue(Reflex.sure("bilal khan ko whatsapp par call karo", ::app, people) is Cmd.WaCall)
        assertTrue((Reflex.sure("ammi ko video call karo", ::app, people) as Cmd.WaCall).video)
        assertNull(Reflex.sure("ammi ko call karo", ::app))
        assertNull(Reflex.sure("saima ko call karo", ::app, people))
        assertNull(Reflex.sure("ammi ko message karo", ::app, people))
        assertNull(quick("tuth band karo"))
    }

    @Test fun live_talk_starts_only_when_asked() {
        for (t in listOf("live", "live talk", "baat karo", "let's talk", "gup shup karo", "go live")) assertEquals(t, Cmd.Control("live"), CommandParser.parse(CommandParser.clean(t)))
        for (t in listOf("ali se baat karao", "ammi ko call karo", "live cricket score")) assertFalse(t, CommandParser.parse(CommandParser.clean(t)) == Cmd.Control("live"))
    }

    @Test fun her_own_echo_does_not_interrupt_her_but_you_do() {
        val g = EchoGate(false)
        assertTrue(g.pass(0.05, false))
        var through = 0
        repeat(100) { if (g.pass(0.05 + 0.01 * (it % 3), true)) through++ }
        assertTrue("$through", through <= 1)
        repeat(60) { g.pass(0.05, true) }
        assertFalse(g.pass(0.07, true))
        g.pass(0.2, true)
        g.pass(0.2, true)
        assertTrue(g.pass(0.2, true))
        val worn = EchoGate(true)
        assertTrue(worn.pass(0.001, true))
    }

    @Test fun packed_voice_sounds_the_same() {
        val a = ShortArray(4000) { (9000 * kotlin.math.sin(it / 7.0) * kotlin.math.sin(it / 900.0)).toInt().toShort() }
        val b = ReadyVoice.unpack(ReadyVoice.pack(a))
        val noise = a.indices.sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }
        val sound = a.sumOf { (it * it).toDouble() }
        assertTrue("${sound / noise}", sound / noise > 1500)
        assertEquals(a.size, ReadyVoice.pack(a).size)
    }

    @Test fun ready_voice_files_are_named_by_voice_and_line_and_trimmed() {
        assertEquals(ReadyVoice.name("a", "hi"), ReadyVoice.name("a", "hi"))
        assertFalse(ReadyVoice.name("a", "hi") == ReadyVoice.name("b", "hi"))
        val d = File.createTempFile("voice", "").apply { delete(); mkdirs() }
        for (i in 0 until 10) File(d, "$i.pcm").apply { writeBytes(ByteArray(1000)); setLastModified(1_000_000L * (i + 1)) }
        ReadyVoice.trim(d, 5000)
        assertEquals(listOf("6.pcm", "7.pcm", "8.pcm", "9.pcm"), d.listFiles()!!.map { it.name }.sorted())
        d.deleteRecursively()
    }
}
