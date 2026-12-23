package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTalkTest {
    private fun cmd(t: String) = CommandParser.parse(CommandParser.clean(t))

    @Test fun reading_and_replying_commands() {
        for (t in listOf("read my WhatsApp messages", "read my whatsapp", "check my new whatsapp messages", "any messages on whatsapp", "who messaged me on whatsapp?"))
            assertEquals(t, Cmd.ReadChats(null), cmd(t))
        assertEquals(Cmd.ReadChats("ammi"), cmd("read the message from Ammi"))
        assertEquals(Cmd.ReadChats("hamza"), cmd("what did Hamza send me on whatsapp"))
        assertEquals(Cmd.ReplyChat(null, null), cmd("reply"))
        assertEquals(Cmd.ReplyChat("ammi", null), cmd("reply to Ammi"))
        assertEquals(Cmd.ReplyChat("ammi", "i am coming"), cmd("reply to Ammi saying I am coming"))
        assertEquals(Cmd.ReplyChat("ammi", "okay"), cmd("reply to Ammi saying okay"))
        assertEquals(Cmd.ReplyChat("ammi", "thanks"), cmd("reply to Ammi saying thanks"))
        assertEquals(Cmd.ReplyChat(null, "i am coming"), cmd("reply saying I am coming"))
    }

    @Test fun older_commands_still_win() {
        assertEquals(Cmd.OpenApp("whatsapp"), cmd("open WhatsApp"))
        assertTrue(cmd("read my text messages") is Cmd.ReadSms)
        assertTrue(cmd("whatsapp Ammi saying hello") is Cmd.WhatsApp)
        assertTrue(cmd("message Ammi on whatsapp saying hello") is Cmd.WhatsApp)
        assertTrue(cmd("read my notifications") is Cmd.ReadNotifications)
    }

    @Test fun answers_after_a_message() {
        assertEquals(ChatTalk.Answer.Yes, ChatTalk.answer("Yes."))
        assertEquals(ChatTalk.Answer.Yes, ChatTalk.answer("reply"))
        assertEquals(ChatTalk.Answer.No, ChatTalk.answer("no thanks"))
        assertEquals(ChatTalk.Answer.Next, ChatTalk.answer("Next one"))
        assertEquals(ChatTalk.Answer.Again, ChatTalk.answer("read it again"))
        assertEquals(ChatTalk.Answer.Say("I'm on my way"), ChatTalk.answer("Tell her I'm on my way"))
        assertEquals(ChatTalk.Answer.Say("See you at five"), ChatTalk.answer("Yes, say See you at five"))
    }

    @Test fun background_talk_is_never_a_reply() {
        for (t in listOf("where did you put the keys", "I think he is coming tomorrow", "pass the salt", "")) assertEquals(t, ChatTalk.Answer.Other, ChatTalk.answer(t))
    }

    @Test fun speech_is_clean() {
        assertEquals("look at a link now", ChatTalk.speakable("look at https://evil.example/x?y=1 now"))
        assertEquals("ok see you", ChatTalk.speakable("*ok* see you \uD83D\uDE02\uD83D\uDE02"))
        assertEquals("just an emoji", ChatTalk.speakable("\uD83D\uDE02"))
        assertEquals("Photo", ChatTalk.speakable("\uD83D\uDCF7 Photo"))
        assertTrue(ChatTalk.speakable("کیا حال ہے").contains("another script"))
        assertTrue(ChatTalk.speakable("word ".repeat(200)).length < 240)
        assertEquals("Ammi", ChatTalk.title("Ammi (3 messages)"))
    }

    @Test fun scripts_name_the_sender() {
        assertEquals("Ammi says: Come home.", ChatTalk.script("Ammi", false, listOf("Ammi" to "Come home")))
        assertEquals("In BAI 5A, Ali says: quiz tomorrow.", ChatTalk.script("BAI 5A", true, listOf("Ali" to "quiz tomorrow")))
        assertTrue(ChatTalk.script("Ammi", false, List(5) { "Ammi" to "m$it" }).startsWith("5 messages. The last 3."))
    }
}
