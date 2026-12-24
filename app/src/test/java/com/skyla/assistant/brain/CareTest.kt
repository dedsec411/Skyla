package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

class CareTest {
    private fun cmd(s: String) = CommandParser.parse(CommandParser.clean(s))

    @Before fun reset() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))
        Medicines.load("") {}
        Madad.load("") {}
    }

    @Test fun medicines() {
        assertEquals(Cmd.Medicine("add", "panadol", listOf(480, 1260)), cmd("Panadol ki dawai subah 8 baje aur raat 9 baje"))
        assertEquals(Cmd.Medicine("add", "panadol", listOf(480, 1260)), cmd("panadol ki dawai yaad dilana subah aath baje aur raat nau baje"))
        assertEquals(Cmd.Medicine("add", "metformin", listOf(540, 1260)), cmd("remind me to take metformin at 9 am and 9 pm"))
        assertEquals(Cmd.Medicine("add", "vitamin d", listOf(840)), cmd("vitamin d ki goli lunch ke baad"))
        assertEquals(Cmd.Medicine("add", "loprin", listOf(1290)), cmd("roz raat sarhe nau baje loprin ki tablet yaad dilana"))
        assertTrue(cmd("remind me at five pm to take my medicine") is Cmd.Reminder)
        assertEquals(Cmd.Medicine("add", "panadol", listOf(1200)), cmd("remind me to take panadol every day at 8 pm"))
        for (s in listOf("dawai le li", "maine dawai le li hai", "i took my medicine", "meri dawai kha li")) assertEquals(s, "taken", (cmd(s) as Cmd.Medicine).op)
        for (s in listOf("meri dawai kab hai", "what are my medicines", "agli dawai kab hai", "kaunsi dawai leni hai")) assertEquals(s, "list", (cmd(s) as Cmd.Medicine).op)
        assertEquals(Cmd.Medicine("remove", "panadol"), cmd("panadol ki dawai hatao"))
    }

    @Test fun medicineNagsUntilTaken() {
        val c = Calendar.getInstance().apply { set(2026, 11, 25, 7, 50, 0); set(Calendar.MILLISECOND, 0) }
        Medicines.add("Panadol", listOf(480))
        val first = Medicines.alerts(c).minByOrNull { it.at }!!
        assertEquals("Medicine time: Panadol.", first.text)
        c.set(Calendar.HOUR_OF_DAY, 8)
        c.set(Calendar.MINUTE, 1)
        assertEquals("Did you take Panadol?", Medicines.alerts(c).minByOrNull { it.at }!!.text)
        assertEquals(1, Medicines.take(c).size)
        assertTrue(Medicines.alerts(c).minByOrNull { it.at }!!.at - c.timeInMillis > 20 * 3_600_000L)
        assertEquals(0, Medicines.take(c).size)
    }

    @Test fun madadNeedsAClearCall() {
        for (s in listOf("madad", "mujhe madad chahiye", "bachao", "emergency")) assertEquals(s, Cmd.Madad, cmd(s))
        for (s in listOf("help", "help me with my homework", "assignment mein madad karo", "what is an emergency fund", "help me")) assertFalse(s, cmd(s) === Cmd.Madad)
        val m = Madad.message("Wasiq", 34.0151 to 71.5249, 1)
        assertTrue(m, m.contains("https://maps.google.com/?q=34.01510,71.52490") && m.contains("Wasiq"))
        assertTrue(Madad.message("Wasiq", null, null).contains("Location nahi mili"))
        assertTrue(CommandPolicy.allowedWhileLocked(Cmd.Madad))
    }

    @Test fun ramzan() {
        assertEquals(Cmd.Fasting("on", null), cmd("sehri ka alarm lagao"))
        assertEquals(Cmd.Fasting("on", 60), cmd("sehri alarm 60 minute pehle lagao"))
        assertEquals(Cmd.Fasting("off", null), cmd("sehri iftar alarm band karo"))
        assertEquals(Cmd.Fasting("when", null), cmd("ramzan kab hai"))
        assertEquals(Cmd.Namaz("iftar"), cmd("iftar kab hai"))
        val n = Ramzan.next(LocalDate.of(2026, 12, 25))
        assertTrue(n.toString(), n in LocalDate.of(2027, 2, 6)..LocalDate.of(2027, 2, 10))
        val c = Calendar.getInstance().apply { set(2027, 1, 12, 1, 0, 0) }
        val a = Ramzan.alerts(34.0151, 71.5249, c, 45, true).sortedBy { it.at }
        assertTrue(a[0].text, a[0].text.startsWith("Wake up for sehri"))
        assertEquals(35 * 60_000L, a[1].at - a[0].at)
        assertTrue(a[2].text.startsWith("It's iftar"))
    }

    @Test fun cricket() {
        assertEquals(Cmd.Cricket(""), cmd("cricket score"))
        assertEquals(Cmd.Cricket("Pakistan"), cmd("pak ka score kya hai"))
        assertEquals(Cmd.Cricket("pakistan"), cmd("what's the pakistan cricket score"))
        assertEquals(Cmd.Cricket(""), cmd("match ka score batao"))
        for (s in listOf("open cricket game", "what is my credit score", "play a cricket song")) assertFalse(s, cmd(s) is Cmd.Cricket)
        val live = Cricket.Match("a", listOf("Pakistan", "New Zealand"), "Pakistan need 40 runs in 30 balls", listOf(Cricket.Score("New Zealand Inning 1", 171, 6, "20"), Cricket.Score("Pakistan Inning 1", 132, 3, "15")), true, false)
        val old = live.copy(name = "b", ended = true)
        assertEquals(live, Cricket.pick(listOf(old, live), ""))
        assertNull(Cricket.pick(listOf(live), "Australia"))
        assertEquals("Pakistan against New Zealand. New Zealand 171 for 6 in 20 overs, Pakistan 132 for 3 in 15 overs. Pakistan need 40 runs in 30 balls.", Cricket.say(live))
    }

    @Test fun modes() {
        assertEquals(Cmd.Mode("easy", true), cmd("ammi mode on"))
        assertEquals(Cmd.Mode("easy", true), cmd("ammi abbu mode"))
        assertEquals(Cmd.Mode("easy", false), cmd("easy mode band karo"))
        assertEquals(Cmd.Mode("bike", true), cmd("bike mode on karo"))
        assertEquals(Cmd.Mode("bike", true), cmd("main bike chala raha hoon"))
        assertEquals(Cmd.Mode("bike", false), cmd("bike mode off"))
        assertEquals(Cmd.Study("quiz"), cmd("mera quiz lo"))
        assertEquals(Cmd.Study("timetable"), cmd("scan my timetable"))
        assertTrue(cmd("CN quiz on friday at 10") !is Cmd.Study)
        assertEquals(Cmd.Clip("salam doston"), cmd("make a clip saying salam doston"))
    }

    @Test fun meriJaanWakesHerToo() {
        CommandParser.alsoJaan = true
        try {
            assertEquals("torch on karo", CommandParser.stripWake("meri jaan torch on karo"))
            assertEquals("torch on karo", CommandParser.stripWake("Mary John, torch on karo"))
            assertEquals("meri jaan ko call karo", CommandParser.stripWake("meri jaan ko call karo"))
            assertEquals("open youtube", CommandParser.stripWake("Skyla open youtube"))
        } finally {
            CommandParser.alsoJaan = false
        }
        assertEquals("meri jaan torch", CommandParser.stripWake("meri jaan torch"))
    }

    private val notes = """
        A router is a device that forwards packets between networks.
        TCP: a reliable protocol that guarantees ordered delivery of data.
        The OSI model has 7 layers and each layer serves the one above it.
        Mitochondria produce most of the energy that a living cell needs.
        Deadlock is a state where two processes wait for each other forever.
    """.trimIndent()

    @Test fun quizFromNotes() {
        val cards = Quiz.cards(notes, 10, Random(1))
        println(cards)
        val answers = cards.map { it.answer.lowercase() }
        assertTrue(answers.toString(), answers.containsAll(listOf("router", "tcp", "7", "deadlock")))
        val layers = cards.first { it.answer == "7" }
        assertTrue(layers.ask, layers.ask.contains("blank") && !layers.ask.contains("7"))
        assertTrue(Quiz.right(layers, "seven"))
        assertFalse(Quiz.right(layers, "seventeen"))
        assertTrue(Quiz.right(Quiz.Card("", "Deadlock", ""), "it's a dead lock"))
        assertTrue(Quiz.right(Quiz.Card("", "Transmission Control Protocol", ""), "transmission control protocol"))
        assertFalse(Quiz.right(Quiz.Card("", "router", ""), "switch"))
    }

    private fun box(t: String, x: Int, y: Int, w: Int = 120, h: Int = 24) = Timetable.Box(t, x, y, x + w, y + h)

    @Test fun timetableWithDaysDown() {
        val b = listOf(
            box("08:30-09:50", 200, 50), box("10:00-11:20", 400, 50), box("11:30-12:50", 600, 50), box("2:00-3:20", 800, 50),
            box("Monday", 20, 150), box("Tuesday", 20, 250), box("Wednesday", 20, 350),
            box("DAA", 210, 140), box("Room 12", 210, 166), box("Computer Networks", 410, 150), box("Lab-3", 410, 176),
            box("Break", 610, 250), box("Operating Systems", 805, 250), box("DAA C-14", 205, 350)
        )
        val l = Timetable.read(b)
        println(l)
        assertEquals(4, l.size)
        assertEquals(Lesson("DAA", 1, 510, 590, "ROOM 12"), l[0])
        assertEquals(Lesson("Computer Networks", 1, 600, 680, "LAB-3"), l[1])
        assertEquals(Lesson("Operating Systems", 2, 840, 920, null), l[2])
        assertEquals(Lesson("DAA", 3, 510, 590, "C-14"), l[3])
    }

    @Test fun timetableWithDaysAcross() {
        val b = listOf(
            box("Time", 10, 20), box("Mon", 200, 20), box("Tue", 400, 20), box("Wed", 600, 20),
            box("9:00", 20, 120), box("10:30", 20, 220), box("12:00", 20, 320),
            box("Calculus", 190, 120), box("Physics", 400, 222), box("Physics", 600, 122), box("Lunch", 200, 220)
        )
        val l = Timetable.read(b)
        println(l)
        assertEquals(listOf(Lesson("Calculus", 1, 540, 630, null), Lesson("Physics", 2, 630, 720, null), Lesson("Physics", 3, 540, 630, null)), l)
    }

    @Test fun timetableAsAList() {
        val l = Timetable.read(listOf(box("Monday", 10, 10), box("DAA 9:00 to 10:30 C-12", 10, 60, 400), box("CN 11:00 to 12:30", 10, 100, 400), box("Tuesday", 10, 150), box("ML 2 pm to 3 pm", 10, 200, 400)))
        println(l)
        assertEquals(3, l.size)
        assertEquals(1, l[1].day)
        assertEquals(2, l[2].day)
    }
}
