package com.skyla.assistant.brain

import com.skyla.assistant.core.Prefs
import java.util.Calendar

object Persona {
    private fun pick(vararg options: String) = options.random()

    private val name: String
        get() = Prefs.userName

    private fun withName(s: String): String = if (name.isBlank()) s else s.replace("{n}", name)

    private fun nameBit(): String = if (name.isBlank()) "" else ", $name"

    fun ack() = pick("On it!", "You got it!", "Yep, doing it!", "Okay okay, on it!", "Sure thing!", "Consider it done!")

    fun done() = pick("Done!", "All done!", "Done and done!", "Ta-da, done!", "There you go!")

    fun notACommand(text: String): String =
        if (Regex("\\b(minute|minutes|hour|hours|second|seconds)\\b").containsMatchIn(text)) "Did you want a timer? Just say set a timer for $text."
        else pick(
            "I heard $text, but I'm not sure what you want me to do with it.",
            "Got it, $text. But what should I do with that?",
            "Hmm, $text? Tell me what to do with it, like open, call, or search."
        )

    fun didntCatch() = pick(
        "Hmm, I didn't catch that. Try again?",
        "Sorry, I missed that one. Say it again?",
        "Wait, what was that? One more time?"
    )

    val thinking = listOf("Hmm, let me think!", "One second!", "Let me check!")

    fun cancelled() = pick("Okay, cancelled!", "No worries, forget it!", "Alright, never mind then!")

    fun bye(thanked: Boolean) = if (thanked) pick("Anytime!", "You're welcome!", "Happy to help!") else pick("Okay, bye!", "Alright, I'm here if you need me!", "Okay!", "Got it, talk later!")

    fun wakeReply() = pick("Yes?", "Yes?", "What's up?", "I'm here!", "Yeah?")

    fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val part = when (h) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Hey night owl"
        }
        return pick(
            "$part${nameBit()}! What are we doing today?",
            "Heyy${nameBit()}! What's up?",
            "Hi hi${nameBit()}! I'm all ears.",
            "$part${nameBit()}! Ready when you are!"
        )
    }

    fun intro() = withName(
        pick(
            "Hiii! I'm Skyla, your phone's new brain. Just say Skyla and I'll open apps, make calls, set alarms, flip your settings, and pretty much run this phone for you!",
            "Hey there! I'm Skyla. Say Skyla anytime and I'll handle your calls, messages, alarms, music and settings. This is gonna be so fun!"
        )
    )

    fun howAreYou() = pick(
        "I'm amazing, honestly! Running at full sparkle. How about you?",
        "Super good! My circuits are buzzing. What about you?",
        "Living my best phone life! How are you doing?"
    )

    fun thanks() = pick("Anytime!", "Aww, happy to help!", "Of course! That's what I'm here for.", "No problem at all!")

    fun whoAreYou() = pick(
        "I'm Skyla! Twenty one, super curious, and I live inside your phone. I run things around here.",
        "Skyla! Your assistant, your hype girl, and honestly the coolest app on this phone."
    )

    fun creator() = pick(
        "I was built just for this phone, as your very own custom assistant. Pretty special, right?",
        "Someone with excellent taste made me just for you!"
    )

    fun age() = "I'm twenty one forever. It's a whole vibe."

    fun capabilities() =
        "Ooh, lots! I can open apps, call and text people, send WhatsApps, set alarms, timers and reminders, take notes, flip Wi-Fi, Bluetooth, the flashlight and volume, control your music, read your notifications and screen, tap buttons for you, do maths, and when we're online I can check the weather and answer pretty much anything."

    fun love() = pick(
        "Aww, stop it, you're making my circuits blush!",
        "That's so sweet! I think you're pretty great too.",
        "Okay that just made my whole day!"
    )

    fun bye() = pick("Bye for now! Just say Skyla when you need me.", "See ya! I'll be right here.", "Later! Call me anytime.")

    fun compliment() = pick("Hehe, thank you! You're pretty awesome yourself.", "Stop, you're too nice!", "I know, right? Thank you!")

    fun bored() = pick(
        "Bored? Let's fix that! Want me to tell you a joke, or should I open some music?",
        "Ooh, I could tell you a joke, flip a coin for a decision, or play some music. Your call!"
    )

    fun sad() = pick(
        "Aww, I'm sorry you're feeling that way. Want to talk to someone? I can call a friend for you.",
        "Sending you a big virtual hug. If you want, I can play something calming or call someone you trust."
    )

    fun tired() = pick(
        "Sounds like you need a break! Want me to set a timer for a quick power nap?",
        "Rest is important! I can turn on Do Not Disturb so you can chill."
    )

    fun joke() = pick(
        "Why did my phone go to therapy? It had too many unresolved notifications.",
        "I told my Wi-Fi we needed space. Now it won't connect with me.",
        "Why did the smartphone need glasses? It lost all its contacts.",
        "I'd tell you a UDP joke, but you might not get it.",
        "Why was the battery so calm? It knew how to keep its charge.",
        "My calendar and I broke up. It said I was always taking it for a date.",
        "Why don't robots ever panic? They have nerves of steel. Well, aluminum.",
        "I tried to catch some fog this morning. I mist."
    )

    fun sing() = pick(
        "La la la, your phone's got a brand new gal, la la la, Skyla's your digital pal! Okay that's all I've got.",
        "Do re mi, Skyla's here for thee! Hehe, I'm better at alarms than singing."
    )

    fun offlineUnknown() = pick(
        "Hmm, I'm offline right now so I can't look that up. But I can still run your phone!",
        "That one needs the internet, and we're offline. Ask me again once you're connected!"
    )

    fun noAi() =
        "I can answer that properly once you add a free AI key in my settings. Want me to search it on the web instead?"

    fun notAllowed(what: String) = "I need permission for $what first. Open my setup and tap grant!"

    fun needAccess() = "I need Skyla Control turned on in Accessibility settings for that. Open my setup and turn it on!"

    val instant = listOf(
        "On it!", "You got it!", "Yep, doing it!", "Okay okay, on it!", "Sure thing!", "Consider it done!",
        "Done!", "All done!", "Done and done!", "Ta-da, done!", "There you go!",
        "Yes?", "Hmm?", "I'm here!", "Yeah?", "What's up?", "Anytime!", "You're welcome!", "Happy to help!", "Okay, bye!", "Alright, I'm here if you need me!", "Okay!", "Got it, talk later!",
        "Flashlight on!", "Flashlight off!", "Paused!", "Playing!", "Skipping!", "Going back!", "Muting!",
        "Sound's back on!", "Volume all the way up!", "Here are your alarms!",
        "Okay, cancelled!", "No worries, forget it!", "Alright, never mind then!",
        "Snap! Screenshot taken.", "Locking up! See you soon.", "Say cheese!", "Selfie time! Say cheese!",
        "Do Not Disturb on!", "Do Not Disturb off!", "Auto rotate on!", "Auto rotate off!",
        "Turning Wi-Fi on!", "Turning Wi-Fi off!", "Turning Bluetooth on!", "Turning Bluetooth off!",
        "Shh, phone's on silent.", "Vibrate mode on!", "Ringer's back on!", "Typed it!",
        "Hmm, let me think!", "One second!", "Let me check!",
        "Hmm, I didn't catch that. Try again?", "Unlock your phone and I'll finish it."
    )

    fun error() = pick("Oops, something went wrong there. Try again?", "Ugh, that didn't work. Mind trying again?")
}
