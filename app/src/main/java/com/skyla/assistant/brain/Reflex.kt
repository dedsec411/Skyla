package com.skyla.assistant.brain

object Reflex {
    internal var least = 0.85f
    internal var apart = 0.12f
    internal var appLeast = 0.86f

    private val opens = Regex("^(.{3,16}?) (?:kholo|khol do|khol|kho|hholo|chalao|chala do|chala)$")
    private val lead = Regex("^(?:yaar|bhai|zara|acha|please|jaldi se|haan)\\s+")
    private val end = Regex("\\s+(?:yaar|bhai|please|na|zara|abhi)$")

    fun allowed(c: Cmd?): Boolean = when (c) {
        is Cmd.Flashlight -> c.on != null
        is Cmd.Toggle -> c.on != null
        is Cmd.Volume, is Cmd.Brightness, is Cmd.Ringer, is Cmd.Media, is Cmd.OpenApp -> true
        is Cmd.Camera -> true
        is Cmd.Status -> c.what in setOf("time", "date", "battery")
        is Cmd.Global -> c.what in setOf("home", "back", "screenshot", "lock")
        is Cmd.Control -> c.what == "quiet"
        else -> false
    }

    fun sure(heard: String, app: (String) -> Float = { 0f }): Cmd? {
        var t = CommandParser.clean(heard)
        repeat(2) { t = t.replace(lead, "").replace(end, "") }
        if (t.isBlank() || t.split(" ").size > 7) return null
        val h = RomanUrdu.translate(t, app = app, guess = false)?.takeIf { it.sure && it.score >= 0.93f }
            ?: return CommandParser.parse(t).takeIf { t.split(" ").size <= 3 && (it is Cmd.Flashlight && it.on != null || it is Cmd.Toggle && it.on != null) } ?: near(t, app)
        val c = CommandParser.parse(h.english)
        if (!allowed(c)) return null
        if (c is Cmd.OpenApp && app(c.name) < 0.95f) return if (app(c.name) >= appLeast) c else null
        return c
    }

    private fun near(t: String, app: (String) -> Float): Cmd? {
        if (t.split(" ").size < 2) return null
        RomanUrdu.nearest(t)?.takeIf { it.score >= least && it.gap >= apart }?.let { return CommandParser.parse(it.english).takeIf(::allowed) }
        val name = opens.find(t)?.groupValues?.get(1)?.trim() ?: return null
        return if (app(name) >= appLeast) Cmd.OpenApp(name) else null
    }
}
