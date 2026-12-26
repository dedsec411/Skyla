package com.skyla.assistant.brain

import com.skyla.assistant.core.Net
import com.skyla.assistant.ears.WakeCheck
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class PhoneLogTest {
    private lateinit var server: ServerSocket
    private val seen = CopyOnWriteArrayList<String>()
    private lateinit var base: String
    private val flash = "gemini-flash-latest"
    private val slowModels = CopyOnWriteArrayList<String>()

    @Before fun up() {
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        base = "http://127.0.0.1:${server.localPort}/generativelanguage.googleapis.com/v1"
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val c = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { c.use(::answer) } }
            }
        }
    }

    private fun answer(c: Socket) {
        val r = c.getInputStream().bufferedReader()
        var size = 0
        while (true) {
            val h = r.readLine() ?: return
            if (h.isEmpty()) break
            if (h.startsWith("content-length:", true)) size = h.substringAfter(":").trim().toInt()
        }
        val body = CharArray(size).also { var at = 0; while (at < size) at += r.read(it, at, size - at) }.concatToString()
        seen.add(body)
        val (code, text) = when {
            "minimal" in body && "lite" !in body -> 400 to "Thinking level MINIMAL is not supported for this model."
            body.endsWith(" json") && "nojson" in body -> 400 to "response_format is not supported"
            else -> {
                if (slowModels.any { it in body }) Thread.sleep(4000)
                200 to "ok:$body"
            }
        }
        c.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: ${text.length}\r\nConnection: close\r\n\r\n$text".toByteArray())
    }

    @After fun down() = server.close()

    private fun say(line: AiLine, model: String, ms: Long = 3000) = line.post(base, model, emptyMap(), System.currentTimeMillis() + ms, { true }) {
        "$model ${it.effort} ${if (it.json) "json" else "text"}"
    }

    @Test fun flash_is_never_asked_for_a_level_it_refuses() {
        assertEquals("ok:$flash low json", say(AiLine(AiShape()), flash))
        assertEquals(listOf("$flash low json"), seen.toList())
        assertEquals(listOf("minimal", "low"), AiShape.levels(base, AiShape.QUICK))
        assertEquals(emptyList<String>(), AiShape.levels("https://api.groq.com/openai/v1", "llama"))
        assertNull(AiShape.backup("https://api.groq.com/openai/v1", "llama"))
        assertNull(AiShape.backup(base, "gemini-3.5-flash-lite"))
    }

    @Test fun a_refused_setting_is_dropped_once_and_remembered() {
        val shape = AiShape()
        val f = shape.form(base, AiShape.QUICK)
        assertTrue(shape.refused(base, AiShape.QUICK, f, "Thinking level MINIMAL is not supported"))
        assertEquals("low", shape.form(base, AiShape.QUICK).effort)
        assertTrue(shape.form(base, AiShape.QUICK).json)
        val line = AiLine(AiShape())
        assertEquals("ok:gemini-nojson low text", say(line, "gemini-nojson"))
        val before = seen.size
        say(line, "gemini-nojson")
        assertEquals(1, seen.size - before)
    }

    @Test fun every_form_refused_ends_in_the_error() {
        val shape = AiShape()
        var n = 0
        while (shape.refused(base, flash, shape.form(base, flash), "bad request")) n++
        assertTrue(n in 1..3)
    }

    @Test fun a_slow_model_is_overtaken_by_the_quick_one() {
        slowModels.add("$flash ")
        val line = AiLine(AiShape())
        val t = System.currentTimeMillis()
        val won = AiRace.run({ say(line, flash, 9000) }, { say(line, AiShape.QUICK, 9000) }, 600, 9000) { true }!!
        val took = System.currentTimeMillis() - t
        assertEquals(1, won.runner)
        assertTrue("$took", took in 550..2500)
    }

    @Test fun a_failure_starts_the_backup_at_once_and_two_failures_report_the_first() {
        val t = System.currentTimeMillis()
        val won = AiRace.run<String>({ throw Net.HttpError(429, "") }, { "hi" }, 5000, 9000) { true }!!
        assertEquals("hi", won.value)
        assertTrue(System.currentTimeMillis() - t < 1000)
        val e = runCatching { AiRace.run<String>({ throw Net.HttpError(401, "") }, { throw java.io.IOException("x") }, 100, 2000) { true } }.exceptionOrNull()
        assertEquals(401, (e as Net.HttpError).code)
    }

    @Test fun silence_from_both_ends_on_time_and_a_cancel_ends_at_once() {
        val t = System.currentTimeMillis()
        val e = runCatching { AiRace.run<String>({ Thread.sleep(3000); "a" }, { Thread.sleep(3000); "b" }, 100, 700) { true } }.exceptionOrNull()
        assertTrue(e is java.net.SocketTimeoutException)
        assertTrue(System.currentTimeMillis() - t < 1200)
        assertNull(AiRace.run({ Thread.sleep(2000); "a" }, null, 100, 5000) { false })
    }

    @Test fun real_calls_pass_and_overheard_talk_does_not() {
        for (t in listOf("Skyla", "His Kyla", "Kayla", "Gaila", "Sakaila", "Scala.", "Scalar", "Hey, Skylar", "He is Kyla", "These Guyla", "Sky la", "Us Kai love", "He's Scarla", "Tokyla", "The skylo", "Please Kyla"))
            assertTrue(t, WakeCheck.like(t))
        for (t in listOf("", "We're taking", "Uska wakarta", "Police Valone in Koppala", "This guy from Azamo", "Pakistan may in Killab", "text the Hinda Gankimuschilad", "mediatry games cargo", "Subcoach guys attorn shared", "Come on, give them must get me come there too. Woula.", "Muskill Almarta Mutere"))
            assertFalse(t, WakeCheck.like(t))
        assertTrue(WakeCheck.repeated(1000, 6000))
        assertFalse(WakeCheck.repeated(1000, 12000))
        assertFalse(WakeCheck.repeated(0, 500))
    }

    @Test fun a_follow_up_as_loud_as_the_command_is_for_her() {
        assertTrue(Hearing.forMe(116, 118, "gana band kya", false))
        assertTrue(Hearing.forMe(70, 118, "gana band kya", true))
        assertFalse(Hearing.forMe(70, 118, "gana band kya", false))
        assertFalse(Hearing.forMe(25, 30, "some quiet talk", true))
        assertFalse(Hearing.forMe(100, 100, "haan", false))
    }
}
