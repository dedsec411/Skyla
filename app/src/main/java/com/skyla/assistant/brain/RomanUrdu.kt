package com.skyla.assistant.brain

object RomanUrdu {
    data class Heard(val english: String, val score: Float, val sure: Boolean = true, val trust: Float = 1f)

    private val fixed: List<Pair<String, List<String>>> = listOf(
        "turn on the flashlight" to listOf("torch on karo", "torch on kar do", "torch jalao", "torch jala do", "light jalao", "light jala do", "light on karo", "flashlight on karo", "torch chalao"),
        "turn off the flashlight" to listOf("torch band karo", "torch band kar do", "torch off karo", "torch bujhao", "light band karo", "light bujhao", "light off karo", "flashlight band karo"),
        "what time is it" to listOf("time kya hua hai", "time kya hai", "kya time hua hai", "kitne baje hain", "kitne baje hai", "time batao"),
        "what is the date" to listOf("aaj kya tareekh hai", "aaj kaun sa din hai", "aaj kya din hai", "aaj ki tareekh", "aaj date kya hai", "date kya hai"),
        "how much battery" to listOf("battery kitni hai", "battery kitni bachi hai", "battery kitni reh gayi hai", "charging kitni hai", "battery batao"),
        "what's the weather" to listOf("mausam kaisa hai", "aaj mausam kaisa hai", "mausam batao", "mausam ka haal batao"),
        "volume down" to listOf("awaz kam karo", "awaz kam kar do", "awaz ahista karo", "volume kam karo"),
        "volume up" to listOf("awaz zyada karo", "awaz barhao", "awaz barha do", "awaz tez karo", "awaz oonchi karo", "volume zyada karo", "volume barhao", "volume barha do"),
        "mute" to listOf("awaz band karo", "volume band karo"),
        "play music" to listOf("gana chalao", "gana chala do", "gana lagao", "gaane chalao", "music chalao", "music lagao"),
        "pause the music" to listOf("gana band karo", "gana band kar do", "music band karo"),
        "next song" to listOf("agla gana", "agla gana chalao", "agla gana lagao", "dusra gana lagao", "next gana"),
        "previous song" to listOf("pichla gana", "pichla gana chalao", "pichla gana lagao"),
        "turn on wifi" to listOf("wifi on karo", "wifi chalao"),
        "turn off wifi" to listOf("wifi band karo", "wifi off karo", "wifi band kar do"),
        "turn on bluetooth" to listOf("bluetooth on karo", "bluetooth chalao"),
        "turn off bluetooth" to listOf("bluetooth band karo", "bluetooth off karo"),
        "turn on mobile data" to listOf("data on karo", "mobile data on karo", "internet on karo", "internet on kar do", "internet chalao"),
        "turn off mobile data" to listOf("data band karo", "mobile data band karo", "internet band kar do", "internet band karo"),
        "turn on hotspot" to listOf("hotspot on karo", "hotspot chalao"),
        "turn off hotspot" to listOf("hotspot band karo"),
        "lock the phone" to listOf("phone lock karo", "phone lock kar do", "screen lock karo"),
        "take a screenshot" to listOf("screenshot lo", "screenshot le lo", "screenshot lelo"),
        "read my notifications" to listOf("notifications parho", "notification parho", "notifications sunao", "notifications batao", "meri notifications parho"),
        "read my whatsapp messages" to listOf("message parho", "messages parho", "mere message parho", "messages sunao", "whatsapp parho", "whatsapp message parho", "whatsapp ke message parho", "whatsapp message sunao"),
        "read my texts" to listOf("sms parho", "sms sunao"),
        "reply" to listOf("jawab do", "jawab de do", "reply karo"),
        "silent mode" to listOf("phone silent karo", "phone silent kar do", "silent karo", "phone silent par lagao"),
        "vibrate mode" to listOf("phone vibrate karo", "phone vibrate par lagao"),
        "ringer on" to listOf("silent hatao", "phone normal karo"),
        "brightness down" to listOf("roshni kam karo", "brightness kam karo", "screen ki roshni kam karo"),
        "brightness up" to listOf("roshni zyada karo", "roshni barhao", "brightness zyada karo", "brightness barhao"),
        "take a photo" to listOf("tasveer lo", "tasveer khencho", "photo lo", "photo khencho"),
        "take a selfie" to listOf("selfie lo", "selfie khencho"),
        "go home" to listOf("home par jao", "ghar wali screen"),
        "go back" to listOf("wapis jao", "wapas jao", "peeche jao"),
        "read my notes" to listOf("mere notes parho", "notes parho", "notes sunao"),
        "what are my reminders" to listOf("mere reminders batao", "reminders batao"),
        "next alarm" to listOf("agla alarm kab hai", "alarm kab ka hai"),
        "good night" to listOf("shab bakhair"),
        "stop" to listOf("chup ho jao", "chup karo", "bas karo"),
        "thank you" to listOf("shukriya", "bohat shukriya", "khuda hafiz", "allah hafiz", "theek hai shukriya")
    )

    private val hours = listOf(
        1 to listOf("aik", "ek", "one"), 2 to listOf("do", "two"), 3 to listOf("teen", "three"), 4 to listOf("chaar", "four"),
        5 to listOf("paanch", "five"), 6 to listOf("chay", "chhe", "six"), 7 to listOf("saat", "seven"), 8 to listOf("aath", "eight"),
        9 to listOf("nau", "nine"), 10 to listOf("das", "ten"), 11 to listOf("gyarah", "eleven"), 12 to listOf("barah", "twelve")
    )
    private val times = listOf("subah" to "am", "dopehar" to "pm", "shaam" to "pm", "raat" to "night", "" to "")
    private val lengths = hours + listOf(
        15 to listOf("pandrah", "fifteen"), 20 to listOf("bees", "twenty"), 25 to listOf("pachees", "twenty five"),
        30 to listOf("tees", "thirty"), 40 to listOf("chalees", "forty"), 45 to listOf("pentalees", "forty five"), 50 to listOf("pachaas", "fifty")
    )

    private class Phrase(val english: String, spoken: String) {
        val sounds = SoundMatch.sounds(spoken)
    }

    private val fixedSounds by lazy { fixed.flatMap { (en, v) -> v.map { Phrase(en, it) } } }

    private val clockSounds by lazy {
        val out = mutableListOf<Phrase>()
        for ((part, half) in times) for ((h, words) in hours) for (w in words) {
            val suffix = when (half) {
                "" -> ""
                "night" -> if (h in 7..11) " pm" else " am"
                "pm" -> " pm"
                else -> " am"
            }
            for (end in listOf("baje ka alarm lagao", "baje alarm lagao", "baje utha dena", "baje jaga dena"))
                out.add(Phrase("set an alarm for $h$suffix", "$part $w $end"))
        }
        for ((n, words) in lengths) for (w in words) {
            out.add(Phrase("set a timer for $n minutes", "$w minute ka timer lagao"))
            if (n <= 3) out.add(Phrase("set a timer for $n hours", "$w ghante ka timer lagao"))
        }
        out
    }

    private enum class Slot { PERSON, APP }
    private class Tail(val slot: Slot, val english: String, spoken: String) {
        val sounds = SoundMatch.sounds(spoken)
    }

    private val tails by lazy {
        val out = mutableListOf<Tail>()
        fun add(slot: Slot, en: String, vararg v: String) = v.forEach { out.add(Tail(slot, en, it)) }
        add(Slot.PERSON, "call %s on whatsapp", "ko whatsapp par call karo", "ko whatsapp pe call karo", "ko whatsapp call karo", "ko whatsapp par call kar do")
        add(Slot.PERSON, "video call %s on whatsapp", "ko video call karo", "ko whatsapp par video call karo", "ko video call lagao")
        add(Slot.PERSON, "call %s", "ko call karo", "ko call kar do", "ko phone karo", "ko phone kar do", "ko call lagao", "ko phone lagao", "ko phone milao", "se baat karao")
        add(Slot.PERSON, "whatsapp message to %s", "ko whatsapp karo", "ko whatsapp message karo", "ko whatsapp par message karo", "ko whatsapp par message bhejo")
        add(Slot.PERSON, "message to %s", "ko message karo", "ko message bhejo", "ko message kar do", "ko sms karo")
        add(Slot.APP, "open %s", "kholo", "khol do", "open karo", "open kar do", "chalao")
        out
    }

    private val verb = "(?:karo|kardo|kar do|kar dein|karein|krdo|kro|bhejo|bhej do|lagao|laga do|milao)"
    private val typed = listOf(
        Regex("^(.+?) ko (?:jawab|reply) (?:do|de do|karo|kar do) (?:ke|k|kay|keh|that) (.+)$") to "reply to %1 saying %2",
        Regex("^(.+?) ko (?:jawab|reply) (?:do|de do|karo|kar do)$") to "reply to %1",
        Regex("^(.+?) ko (?:whatsapp|wa) (?:par |pe |pr )?(?:message |msg )?$verb (?:ke|k|kay|keh|that) (.+)$") to "whatsapp message to %1 saying %2",
        Regex("^(.+?) ko (?:message|msg|sms) $verb (?:ke|k|kay|keh|that) (.+)$") to "message to %1 saying %2",
        Regex("^(?:whatsapp )(?:par |pe |pr )(.+?) ko (?:message |msg )?$verb (?:ke|k|kay|keh|that) (.+)$") to "whatsapp message to %1 saying %2",
        Regex("^(.+?) ko (?:whatsapp|wa) (?:par |pe |pr )?(?:call|phone) $verb$") to "call %1 on whatsapp",
        Regex("^(.+?) ko video call $verb$") to "video call %1 on whatsapp",
        Regex("^(.+?) ko (?:call|phone) $verb$") to "call %1",
        Regex("^(?:call|phone) $verb (.+?) ko$") to "call %1",
        Regex("^(.+?) (?:kholo|khol do|kholdo|open karo|open kar do)$") to "open %1",
        Regex("^(.+?) ko (?:whatsapp|wa) (?:par |pe |pr )?(?:message |msg )?$verb$") to "whatsapp message to %1",
        Regex("^(.+?) ko (?:message|msg|sms) $verb$") to "message to %1"
    )

    private fun close(a: String, b: String): Float = SoundMatch.nearness(a, b)

    private fun act(sounds: String) = when {
        sounds.length < 7 -> 0.82f
        sounds.length < 10 -> 0.76f
        else -> 0.72f
    }

    private fun ask(sounds: String) = when {
        sounds.length < 7 -> 0.72f
        sounds.length < 10 -> 0.63f
        else -> 0.57f
    }

    private class Best(val english: String, val score: Float, val gap: Float, val sounds: String)

    private fun rank(said: String, list: List<Phrase>): Best? {
        var top: Phrase? = null
        var topScore = 0f
        val each = HashMap<String, Float>()
        for (p in list) {
            if (kotlin.math.abs(p.sounds.length - said.length) > 6) continue
            val s = close(said, p.sounds)
            if (s > (each[p.english] ?: 0f)) each[p.english] = s
            if (s > topScore) {
                topScore = s
                top = p
            }
        }
        val t = top ?: return null
        val next = each.filterKeys { it != t.english }.values.maxOrNull() ?: 0f
        return Best(t.english, topScore, topScore - next, t.sounds)
    }

    class Near(val english: String, val score: Float, val gap: Float)

    fun nearest(text: String): Near? {
        val said = SoundMatch.sounds(text)
        if (said.length < 5) return null
        return rank(said, fixedSounds)?.let { Near(it.english, it.score, it.gap) }
    }

    private val andKaro = Regex("\\b(?:and|an|in|own) (?=[kcg][aoeu]*[rl])")

    private val story = Regex("\\b(karega|karegi|karenge|kiya|kiye|raha|rahi|rahe|tha|thi|hoon|liya|mujhe|usne|usko|unko)\\b")
    private val saysOff = Regex("\\b(off|of|band|bund|bandh)\\b")
    private val saysOn = Regex("\\bon\\b")

    fun translate(clean: String, person: (String) -> Float = { 0f }, app: (String) -> Float = { 0f }, guess: Boolean = true): Heard? {
        val whole = clean.trim().replace(andKaro, "on ")
        if (whole.length < 4 || whole.length > 160) return null
        val exact = SoundMatch.sounds(UrduGrammar.trim(whole))
        val plain = SoundMatch.sounds(whole)
        fixedSounds.firstOrNull { it.sounds == exact || it.sounds == plain }?.let { return Heard(it.english, 1f) }
        UrduGrammar.translate(whole, app)?.let { return Heard(it, 0.95f) }
        val text = UrduGrammar.trim(whole)
        if (text.length < 5 || text.length > 60) return null
        for ((re, out) in typed) re.find(text)?.let { m ->
            var r = out.replace("%1", m.groupValues[1].trim())
            if (m.groupValues.size > 2) r = r.replace("%2", m.groupValues[2].trim())
            return Heard(r, 1f)
        }
        if (story.containsMatchIn(text)) return null
        NameBook.phrase(text)?.let { return Heard(it, 0.97f) }
        val said = SoundMatch.sounds(text)
        if (said.length < 4) return null
        val offers = mutableListOf<Heard>()

        val (label, p) = (if (guess && !Hearing.isUrdu(text)) HeardModel.guess(said) else null) ?: ("" to 0f)
        val target = label.removePrefix("open ")
        val usable = label.isNotEmpty() && label != "none" && label != "slot" && (target == label || app(target) >= 0.9f)
        if (usable && p >= 0.35f) offers.add(Heard(label, 0.66f + 0.2f * p, p >= 0.6f, p))
        if (label.isEmpty() || (usable && p < 0.35f) || (!usable && p < 0.6f)) rank(said, fixedSounds)?.let {
            if (it.score >= ask(it.sounds)) offers.add(Heard(it.english, it.score, it.score >= act(it.sounds) && it.gap >= 0.05f && (it.score >= 0.9f || !it.english.endsWith("mobile data"))))
        }
        if (said.length >= 12) rank(said, clockSounds)?.let {
            if (it.score >= 0.60f) offers.add(Heard(it.english, it.score, it.score >= 0.74f && it.gap >= 0.08f))
        }

        val words = text.split(" ")
        if (words.size in 2..4) {
            val name = words.dropLast(1).joinToString(" ")
            val end = SoundMatch.sounds(words.last())
            val tail = if (end.isNotEmpty() && end[0] in "kghC") maxOf(close(end, "kolo"), close(end, "holo") - 0.05f) else 0f
            if (tail >= 0.45f && app(name) >= 0.95f) offers.add(Heard("open $name", 0.76f + tail * 0.2f, true))
        }

        val cuts = ArrayList<Triple<Tail, Int, Float>>()
        for (t in tails) {
            var cut = -1
            var score = 0f
            for (i in 2..said.length - 3) {
                if (kotlin.math.abs(said.length - i - t.sounds.length) > 4) continue
                val s = close(said.substring(i), t.sounds)
                if (s > score) {
                    score = s
                    cut = i
                }
            }
            if (cut > 0 && score >= (if (t.slot == Slot.APP) 0.62f else 0.58f)) cuts.add(Triple(t, cut, score))
        }
        for ((t, cut, score) in cuts.sortedByDescending { it.third * 0.9f + it.first.sounds.length * 0.012f }.take(5)) {
            var bestName = ""
            var known = 0f
            for (c in listOf(cut, cut - 1, cut + 1)) {
                if (c < 2 || c > said.length - 3) continue
                val n = said.substring(0, c).replace("S", "sh").replace("C", "ch")
                val k = (if (t.slot == Slot.PERSON) person(n) else app(n)) - (if (c == cut) 0f else 0.06f)
                if (k > known) {
                    known = k
                    bestName = n
                }
            }
            if (known < (if (t.slot == Slot.APP) 0.66f else 0.55f)) continue
            val s = score * 0.6f + known * 0.4f
            offers.add(Heard(t.english.replace("%s", bestName), s, score >= 0.68f && s >= 0.72f && known >= (if (t.slot == Slot.PERSON) 0.88f else 0.8f)))
        }
        val top = offers.maxByOrNull { it.score } ?: return null
        val rival = offers.filter { it.english != top.english }.maxOfOrNull { it.score } ?: 0f
        if (top.trust < 1f) return top
        return if (top.sure && top.score - rival < 0.02f && !top.english.contains(" to ") && !top.english.startsWith("call")) top.copy(sure = false) else top
    }

    fun loose(first: Cmd?): Boolean = when (first) {
        null, is Cmd.WhoWhat, is Cmd.WebSearch, is Cmd.Calculate, is Cmd.YouTube, is Cmd.Chat -> true
        is Cmd.Toggle -> first.on == null
        is Cmd.Timer -> first.seconds == null
        is Cmd.Alarm -> first.time == null && first.inSeconds == null
        else -> false
    }

    fun take(text: String, first: Cmd?, heard: Heard?): Heard? {
        if (heard == null || CommandParser.parse(heard.english) == first) return null
        if (heard.english.startsWith("turn on") && saysOff.containsMatchIn(text)) return null
        if (heard.english.startsWith("turn off") && saysOn.containsMatchIn(text) && !saysOff.containsMatchIn(text)) return null
        val weak = first == null || first is Cmd.WhoWhat || first is Cmd.WebSearch || first is Cmd.Calculate
        return when {
            weak -> heard
            first is Cmd.YouTube || first is Cmd.Chat -> heard.takeIf { it.sure }
            loose(first) -> heard
            else -> heard.takeIf { it.sure && it.score >= 0.84f }
        }
    }

    fun plain(english: String) = english.replaceFirstChar { it.uppercase() }

    internal fun canonical(): List<String> = fixed.map { it.first } + clockSounds.map { it.english }.distinct() + tails.map { it.english.replace("%s", "bilal") }.distinct()
    internal fun spoken(): List<Pair<String, String>> = fixed.flatMap { (en, v) -> v.map { it to en } }
}
