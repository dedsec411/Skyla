package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandParserTest {
    @Test
    fun parsesEveryKnownPhrase() {
    val cases = listOf(
        "cold mom" to "Call\\(who=mom",
        "open you to" to "OpenApp\\(name=youtube",
        "open you tube" to "OpenApp\\(name=youtube",
        "take a note by milk and eggs" to "Note\\(text=buy milk and eggs",
        "turn off vibrate mode" to "Ringer\\(mode=normal",
        "turn off vibrate mode" to "Ringer\\(mode=normal",
        "silent mode off" to "Ringer\\(mode=normal",
        "turn on silent mode" to "Ringer\\(mode=silent",
        "silent mode" to "Ringer\\(mode=silent",
        "disable silent mode" to "Ringer\\(mode=normal",
        "take my phone off silent" to "Ringer\\(mode=normal",
        "turn off the flashlight" to "Flashlight\\(on=false",
        "volume to forty percent" to "Volume\\(op=set",
        "unmute" to "Volume\\(op=unmute",
        "turn off silent mode" to "Ringer\\(mode=normal",
        "brightness to sixty" to "Brightness\\(op=set",
        "turn off do not disturb" to "Toggle\\(what=dnd, on=false",
        "turn on auto rotate" to "Toggle\\(what=rotate, on=true",
        "is bluetooth on" to "Status\\(what=bluetooth",
        "turn off wifi" to "Toggle\\(what=wifi",
        "turn on mobile data" to "Toggle\\(what=data",
        "turn on hotspot" to "Toggle\\(what=hotspot",
        "turn on bluetooth" to "Toggle\\(what=bluetooth",
        "open youtube" to "OpenApp",
        "open calculator" to "OpenApp",
        "open play store" to "OpenApp",
        "open the camera" to "Camera",
        "open bluetooth settings" to "OpenSettings",
        "open gallery" to "OpenApp",
        "open clock" to "OpenApp",
        "open a nonexistent app called zorbaflux" to "OpenApp",
        "pause" to "Media\\(op=pause",
        "send a message to mom saying test message from skyla" to "Sms",
        "send a whatsapp to mom saying hello from skyla" to "WhatsApp",
        "message" to "Sms",
        "set a timer" to "Timer",
        "remind me to drink water in ten minutes" to "Reminder",
        "remind me at nine pm to call ammi" to "Reminder",
        "take a note" to "Note",
        "what is photosynthesis" to "WhoWhat",
        "open notifications" to "Global\\(what=notifications",
        "turn off do not disturb" to "Toggle",
        "start listening" to "wake_on",
        "speak faster" to "faster",
        "speak slower" to "slower",
        "turn off the flashlight" to "Flashlight",
        "open youtube" to "OpenApp",
        "hey skyla open youtube" to "OpenApp\\(name=youtube", "open whatsapp" to "OpenApp\\(name=whatsapp", "launch the camera" to "OpenApp\\(name=camera",
        "open insta" to "OpenApp\\(name=insta", "can you open spotify for me please" to "OpenApp\\(name=spotify", "open you tube" to "OpenApp",
        "call mom" to "Call\\(who=mom", "call ali khan" to "Call\\(who=ali khan", "give dad a call" to "Call\\(who=dad", "call" to "Call\\(who=\\)",
        "dial 0 3 0 0 1 2 3 4 5 6 7" to "Call", "hey skylar call abbu" to "Call\\(who=abbu",
        "text mom i'll be late" to "Sms\\(who=mom i'll be late.*combined=true", "send a message to ahmed saying i am on my way" to "Sms\\(who=ahmed, body=i am on my way",
        "message sara that dinner is ready" to "Sms\\(who=sara, body=dinner is ready", "send a text to zain" to "Sms\\(who=zain, body=null",
        "send a whatsapp to bilal saying are you coming" to "WhatsApp\\(who=bilal, body=are you coming", "whatsapp ammi i reached home" to "WhatsApp.*combined=true",
        "message ali on whatsapp hello bro" to "WhatsApp\\(who=ali, body=hello bro", "read my messages" to "ReadSms", "any new texts" to "ReadSms",
        "set an alarm for seven thirty a m" to "Alarm\\(time=ClockTime\\(hour=7, minute=30, ampm=am", "wake me up at 6" to "Alarm\\(time=ClockTime\\(hour=6",
        "set alarm for 7 pm tomorrow" to "tomorrow=true", "wake me up in twenty minutes" to "inSeconds=1200", "alarm" to "Alarm\\(time=null, inSeconds=null",
        "cancel my alarm" to "ShowAlarms", "when is my next alarm" to "Status\\(what=alarm", "set a timer for five minutes" to "Timer\\(seconds=300",
        "timer for one hour and thirty minutes" to "Timer\\(seconds=5400", "start a ten second countdown" to "Timer\\(seconds=10",
        "remind me to call my mom in ten minutes" to "Reminder\\(text=call my mom, time=null, inSeconds=600", "remind me at five pm to take my medicine" to "Reminder\\(text=take my medicine",
        "remind me to submit the assignment tomorrow at nine" to "Reminder\\(text=submit the assignment.*tomorrow=true", "set a reminder" to "Reminder\\(text=null",
        "what are my reminders" to "ListReminders", "cancel my reminders" to "CancelReminders", "take a note buy milk and eggs" to "Note\\(text=buy milk and eggs",
        "remember that the wifi password is skyla123" to "Note", "read my notes" to "ReadNotes", "clear my notes" to "ClearNotes",
        "turn on the flashlight" to "Flashlight\\(on=true", "flashlight off" to "Flashlight\\(on=false", "torch" to "Flashlight\\(on=null", "open the flashlight" to "Flashlight\\(on=null",
        "turn up the volume" to "Volume\\(op=up", "volume to fifty percent" to "Volume\\(op=set, value=50", "mute" to "Volume\\(op=mute", "max volume" to "Volume\\(op=max", "turn it down" to "Volume\\(op=down",
        "brightness to seventy" to "Brightness\\(op=set, value=70", "dim the screen" to "Brightness\\(op=down", "make it brighter" to "Brightness\\(op=up", "auto brightness" to "Brightness\\(op=auto",
        "turn on wifi" to "Toggle\\(what=wifi, on=true", "turn off bluetooth" to "Toggle\\(what=bluetooth, on=false", "is wifi on" to "Status\\(what=wifi", "toggle wifi" to "Toggle\\(what=wifi, on=null",
        "enable mobile data" to "Toggle\\(what=data, on=true", "turn on airplane mode" to "Toggle\\(what=airplane, on=true", "hotspot on" to "Toggle\\(what=hotspot, on=true",
        "turn on do not disturb" to "Toggle\\(what=dnd, on=true", "turn off auto rotate" to "Toggle\\(what=rotate, on=false", "dark mode on" to "Toggle\\(what=dark, on=true", "turn off wi-fi" to "Toggle\\(what=wifi, on=false",
        "put my phone on silent" to "Ringer\\(mode=silent", "vibrate mode" to "Ringer\\(mode=vibrate",
        "pause the music" to "Media\\(op=pause", "next song" to "Media\\(op=next", "play despacito" to "PlayMusic\\(query=despacito", "play music" to "Media\\(op=play", "play some music" to "Media\\(op=play",
        "what song is this" to "Status\\(what=song", "play shape of you on youtube" to "YouTube\\(query=shape of you",
        "what time is it" to "Status\\(what=time", "what's the date" to "Status\\(what=date", "what's the day today" to "Status\\(what=date", "battery" to "Status\\(what=battery",
        "how much storage do i have" to "Status\\(what=storage", "am i online" to "Status\\(what=network",
        "what's the weather" to "Weather\\(place=null", "weather in lahore" to "Weather\\(place=lahore", "will it rain tomorrow" to "Weather", "what is the weather like in karachi today" to "Weather\\(place=karachi",
        "navigate to faisal mosque" to "Navigate\\(place=faisal mosque", "nearest petrol pump" to "Navigate\\(place=nearest petrol pump", "where is the closest hospital" to "Navigate\\(place=closest hospital", "pizza near me" to "Navigate",
        "search for best phones 2026" to "WebSearch\\(query=best phones 2026", "google how to make biryani" to "WebSearch",
        "what is twenty five times four" to "Calculate", "fifteen percent of two hundred" to "Calculate", "square root of eighty one" to "Calculate", "what's 7 plus 8" to "Calculate",
        "take a selfie" to "Camera\\(selfie=true", "record a video" to "Camera\\(selfie=false, video=true",
        "go home" to "Global\\(what=home", "go back" to "Global\\(what=back", "take a screenshot" to "Global\\(what=screenshot", "lock the phone" to "Global\\(what=lock",
        "open recent apps" to "Global\\(what=recents", "read my notifications" to "ReadNotifications", "clear notifications" to "ClearNotifications",
        "click send" to "Click\\(target=send", "tap on settings" to "Click\\(target=settings", "scroll down" to "Scroll\\(dir=down", "type hello how are you" to "TypeText\\(text=hello how are you",
        "what's on my screen" to "ReadScreen", "open wifi settings" to "OpenSettings\\(page=wifi", "settings" to "OpenSettings\\(page=\\)", "open settings" to "OpenSettings\\(page=\\)", "open phone settings" to "OpenSettings\\(page=\\)",
        "good morning" to "Routine\\(name=morning", "good night" to "Routine\\(name=night", "focus mode" to "Routine\\(name=focus",
        "stop listening" to "Control\\(what=wake_off", "stop" to "Control\\(what=quiet", "repeat that" to "Control\\(what=repeat", "change your voice" to "Control\\(what=voice", "set your wallpaper" to "Control\\(what=wallpaper",
        "my name is wasiq" to "SetName\\(name=Wasiq", "call me boss" to "SetName\\(name=Boss", "what's my name" to "Chat\\(kind=myname",
        "hi" to "Chat\\(kind=greet", "how are you" to "Chat\\(kind=howareyou", "thank you" to "Chat\\(kind=thanks", "tell me a joke" to "Chat\\(kind=joke", "who are you" to "Chat\\(kind=whoareyou",
        "what can you do" to "Chat\\(kind=capabilities", "i love you" to "Chat\\(kind=love", "bye" to "Chat\\(kind=bye", "you are awesome" to "Chat\\(kind=compliment", "flip a coin" to "Chat\\(kind=coin",
        "roll a dice" to "Chat\\(kind=dice", "pick a random number between one and fifty" to "Chat\\(kind=random, extra=1,50", "i'm bored" to "Chat\\(kind=bored",
        "who is the prime minister of pakistan" to "WhoWhat", "what is quantum computing" to "WhoWhat", "how does a rocket work" to "WhoWhat", "cancel" to "Cancel",
        "okay skyla what time is it" to "Status\\(what=time", "skyla turn the wifi off please" to "Toggle\\(what=wifi, on=false", "hey skyla said an alarm for seven thirty" to "Alarm",
        "gaul wasick" to "Call\\(who=wasick", "opened the flashlight" to "Flashlight", "hext mom i am coming" to "Sms",
        "send a whatsapp" to "WhatsApp\\(who=, body=null", "open whatsapp business" to "OpenApp", "what's up" to "Chat\\(kind=greet"
    )
    val wakeCases = listOf(
        "Hey, Skyla, open you tube." to "open you tube.", "nightfall. Hey, Skyla, turn on the flashlight." to "turn on the flashlight.", "La, open YouTube." to "open YouTube.",
        "Hey Skylo, what time is it?" to "what time is it?", "K Skyla, tell me a joke" to "tell me a joke", "Hey Skyla." to "", "Guyla, open YouTube" to "open YouTube", "Sky love open YouTube" to "open YouTube", "skaila torch on karo" to "torch on karo", "Hey Scala, call Mom" to "call Mom",
        "Okay, Skyler, what's the weather like today?" to "what's the weather like today?", "High Skyler" to ""
    )
    var pass = 0
    var fail = 0
    for ((p, e) in cases) {
        val c = CommandParser.clean(p)
        val r = CommandParser.parse(c)?.toString() ?: "null"
        if (Regex(e).containsMatchIn(r)) pass++ else {
            fail++
            println("FAIL  \"$p\" -> \"$c\" -> $r   (expected /$e/)")
        }
    }
    for ((h, e) in wakeCases) {
        val r = CommandParser.stripWake(h)
        if (r == e) pass++ else {
            fail++
            println("FAIL  stripWake(\"$h\") = \"$r\"   (expected \"$e\")")
        }
    }
    println("PARSER REGRESSION: $pass passed, $fail failed, ${cases.size + wakeCases.size} total")
    assertEquals(0, fail)
    }
}
