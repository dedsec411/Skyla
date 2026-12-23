package com.skyla.assistant.brain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PlannerTest {
    private val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 24, 10, 0, 0); set(Calendar.MILLISECOND, 0) }
    private fun cmd(t: String) = CommandParser.parse(CommandParser.clean(t))
    private fun lesson(t: String) = Planner.readLesson(t).single()
    private fun due(t: String): Pair<String, String> = Planner.readDue(t, now)!!.let { d ->
        d.name to java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.US).format(java.util.Date(d.at))
    }

    @After fun reset() {
        Planner.load("") {}
        RoutineBook.load("") {}
    }

    @Test fun timetable_lines() {
        assertEquals(Lesson("DAA", 1, 540, 630, "C-12"), lesson("DAA Monday 9 to 10:30 C-12"))
        assertEquals(Lesson("CN Lab", 5, 840, 960, "lab 3"), lesson("CN lab every friday 2 to 4 in lab 3"))
        assertEquals(Lesson("Machine Learning", 3, 690, null, null), lesson("add a class machine learning on wednesday at 11:30 am"))
        assertEquals(Lesson("DAA", 1, 540, null, null), lesson("DAA on Monday at nine"))
        assertEquals(Lesson("Software Engineering", 2, 480, 570, null), lesson("Software Engineering Tue 8:00-9:30"))
        assertEquals(Lesson("DSA", 4, 660, 780, null), lesson("dsa thursday 11 am to 1 pm"))
        assertEquals(listOf(1, 3), Planner.readLesson("OS mon wed 10 to 11").map { it.day })
        assertTrue(Planner.readLesson("I like pizza on monday").isEmpty())
    }

    @Test fun deadlines() {
        assertEquals("DAA Quiz" to "28 Dec 10:00", due("DAA quiz on monday at 10"))
        assertEquals("CN Assignment" to "5 Jan 23:59", due("CN assignment 5 January"))
        assertEquals("ML Project" to "25 Dec 17:00", due("ML project due tomorrow at 5 pm"))
        assertEquals("OS Exam" to "31 Dec 09:00", due("OS exam next thursday 9 am"))
        assertNull(Planner.readDue("buy milk tomorrow", now))
        assertNull(Planner.readDue("daa quiz", now))
    }

    @Test fun answers() {
        Planner.load("") {}
        Planner.add(Planner.readLesson("DAA thursday 11 to 12 C-12") + Planner.readLesson("CN friday 9 to 10"))
        Planner.add(Planner.readDue("CN quiz tomorrow at 9 am", now)!!)
        assertTrue(Planner.describe("next", now).startsWith("Your next class is DAA at 11"))
        assertTrue(Planner.describe("next", now).endsWith("That's in 60 minutes."))
        assertTrue(Planner.describe("tomorrow", now).startsWith("1 class tomorrow: CN at"))
        assertTrue(Planner.describe("tomorrow", now).contains("Also CN Quiz"))
        assertTrue(Planner.describe("due", now).contains("CN Quiz tomorrow at"))
        assertEquals("No classes on Sunday.", Planner.describe("sunday", now))
    }

    @Test fun alerts_come_in_order() {
        Planner.load("") {}
        Planner.add(Planner.readLesson("DAA thursday 11 to 12"))
        Planner.add(Planner.readDue("CN quiz on monday at 10 am", now)!!)
        val a = Planner.alerts(now, 10)
        assertEquals("DAA starts in 10 minutes.", a[0].text)
        assertEquals(50, (a[0].at - now.timeInMillis) / 60_000L)
        assertTrue(a[1].text.startsWith("CN Quiz is tomorrow"))
        assertEquals("CN Quiz is in two hours.", a[2].text)
        assertTrue(Planner.alerts(now, 0).none { it.text.contains("starts") })
    }

    @Test fun survives_a_restart() {
        var kept = ""
        Planner.load("") { kept = it }
        Planner.add(Planner.readLesson("DAA Monday 9 to 10:30 C-12"))
        Planner.add(Planner.readDue("CN quiz friday 10 am", now)!!)
        val l = Planner.lessons
        val d = Planner.dues
        Planner.load(kept) {}
        assertEquals(l, Planner.lessons)
        assertEquals(d, Planner.dues)
    }

    @Test fun spoken_commands() {
        assertEquals(Cmd.PlanAsk("next"), cmd("what's my next class?"))
        assertEquals(Cmd.PlanAsk("tomorrow"), cmd("what classes do I have tomorrow"))
        assertEquals(Cmd.PlanAsk("monday"), cmd("do I have any classes on monday"))
        assertEquals(Cmd.PlanAsk("due"), cmd("what are my deadlines"))
        assertTrue(cmd("add a class DAA on monday at 9") is Cmd.PlanAdd)
        assertTrue(cmd("I have a CN quiz tomorrow at 10") is Cmd.PlanAdd)
        assertEquals(Cmd.PlanRemove("daa quiz"), cmd("I finished the DAA quiz"))
        assertEquals(Cmd.Routine("morning"), cmd("give me my morning briefing"))
        assertEquals(Cmd.Control("eco_on"), cmd("turn on eco mode"))
        assertEquals(Cmd.Control("eco_off"), cmd("eco mode off"))
        assertEquals(Cmd.Email("sir usman", "the assignment", null), cmd("write an email to Sir Usman about the assignment"))
        assertEquals(Cmd.Ride("airport"), cmd("book a ride to the airport"))
    }

    @Test fun neighbours_are_not_swallowed() {
        assertTrue(cmd("remind me to submit the assignment tomorrow at 9") is Cmd.Reminder)
        assertTrue(cmd("take a note finish the project") is Cmd.Note)
        assertTrue(cmd("add a note buy eggs") is Cmd.Note)
        assertTrue(cmd("set an alarm for 7") is Cmd.Alarm)
        assertTrue(cmd("call my brother") is Cmd.Call)
        assertTrue(cmd("turn on battery saver") is Cmd.Toggle)
    }

    @Test fun routines() {
        RoutineBook.load("") {}
        val steps = RoutineBook.steps("turn on do not disturb\nset a timer for 45 minutes then torch band karo")
        assertEquals(3, steps.size)
        assertNull(RoutineBook.unclear(steps))
        assertEquals("blah gibberish zzz", RoutineBook.unclear(listOf("blah gibberish zzz")))
        RoutineBook.put("Study time", steps)
        assertEquals(Cmd.RunRoutine("study time"), cmd("study time"))
        assertEquals(Cmd.RunRoutine("study time"), cmd("start study time"))
        assertEquals("what time is it", "what time is it".takeIf { cmd(it) == Cmd.Status("time") })
    }

    @Test fun urdu_planner() {
        assertEquals("what's my next class", RomanUrdu.translate("meri agli class kab hai")?.english)
        assertEquals("my schedule tomorrow", RomanUrdu.translate("kal meri classes kya hain")?.english)
        assertEquals("write an email to sir usman", RomanUrdu.translate("sir usman ko email draft karo")?.english)
        assertEquals("book a ride to airport", RomanUrdu.translate("airport ke liye ride book karo")?.english)
    }
}
