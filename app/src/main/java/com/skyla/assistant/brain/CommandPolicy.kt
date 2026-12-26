package com.skyla.assistant.brain

/** Default deny. A weather request must never fall back to home or GPS while locked. */
object CommandPolicy {
    fun allowedWhileLocked(cmd: Cmd?): Boolean = when (cmd) {
        Cmd.Cancel, Cmd.Madad, is Cmd.Calculate, is Cmd.Flashlight -> true
        is Cmd.Fasting -> cmd.op == "when"
        is Cmd.Cricket -> false
        is Cmd.Medicine -> cmd.op == "taken"
        is Cmd.Namaz -> !cmd.what.startsWith("alerts") && !cmd.what.startsWith("hush")
        is Cmd.Guard -> cmd.op == "find" || cmd.op == "arm"
        is Cmd.Focus -> cmd.op == "left"
        is Cmd.Weather -> !cmd.place.isNullOrBlank()
        is Cmd.Status -> cmd.what in setOf("time", "date", "battery", "network")
        is Cmd.Control -> cmd.what in setOf("quiet", "wake_off")
        else -> false
    }

    fun unlockRequired() = Reply("Unlock your phone and ask me again.")
}
