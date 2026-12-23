package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandSafetyTest {
    private fun parse(raw: String) = CommandParser.parse(CommandParser.clean(raw))

    @Test fun rejectsNegatedRequestsBeforeRouting() {
        for (text in listOf("don't delete my notes", "do not clear my notifications",
            "Skyla, please don't cancel my reminders", "never send a message to Ali")) {
            assertEquals(text, Cmd.Cancel, parse(text))
        }
        assertEquals(Cmd.Toggle("dnd", false), parse("turn off do not disturb"))
    }

    @Test fun onlyPublicCommandsRunWhenLocked() {
        for (cmd in listOf(Cmd.Status("time"), Cmd.Status("date"), Cmd.Status("battery"),
            Cmd.Flashlight(true), Cmd.Weather("Karachi"), Cmd.Calculate("2+2"), Cmd.Cancel)) {
            assertTrue(cmd.toString(), CommandPolicy.allowedWhileLocked(cmd))
        }
        for (cmd in listOf(null, Cmd.Weather(null), Cmd.Weather(" "), Cmd.ReadNotes, Cmd.ReadSms,
            Cmd.ReadNotifications, Cmd.ReadScreen,
            Cmd.ListReminders, Cmd.Control("repeat"), Cmd.Status("song"), Cmd.Sms("Ali", "hi"),
            Cmd.Call("Ali"), Cmd.ClearNotes, Cmd.CancelReminders, Cmd.ClearNotifications,
            Cmd.Click("send"), Cmd.TypeText("hi"), Cmd.InApp("Mail", "read"), Cmd.OpenApp("Mail"))) {
            assertFalse(cmd.toString(), CommandPolicy.allowedWhileLocked(cmd))
        }
    }

    @Test fun deletionRequiresAnExplicitTarget() {
        assertEquals(Cmd.ClearNotes, parse("clear all my notes"))
        assertEquals(Cmd.CancelReminders, parse("delete all my reminders"))
        assertEquals(Cmd.ClearNotifications, parse("clear notifications"))
        assertEquals(Cmd.CancelReminder("buy milk"), parse("cancel my reminder to buy milk"))
        assertEquals(Cmd.CancelReminder(""), parse("cancel my reminder"))
        assertEquals(Cmd.Note("delete my notes"), parse("take a note to delete my notes"))
        assertEquals(Cmd.Note("clear notifications"), parse("take a note clear notifications"))
        assertFalse(parse("how do I delete my notes") is Cmd.ClearNotes)
        assertTrue(parse("text Sam saying clear notifications") is Cmd.Sms)
    }
}
